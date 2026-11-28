package com.aurorahub.app.core.store

import com.aurorahub.app.core.data.model.MediaHistoryItem
import com.aurorahub.app.core.data.model.ReaderSettings
import com.aurorahub.app.core.log.Log
import com.aurorahub.app.core.source.model.ContentSource
import kotlinx.atomicfu.atomic
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path.Companion.toPath
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds

/**
 * 本地存储：收藏 / 历史 / 阅读进度 / 阅读器设置 / 自定义源 / 源启停。
 * okio + kotlinx-serialization JSON 文件持久化，内存 StateFlow 供 UI 订阅。
 *
 * R11 变更：
 * 1. 落盘数据带版本号（[StoredPayload]），v1 裸 JSON 读取时自动迁移；
 * 2. 所有「改内存 + 落盘」的复合操作在同一临界区完成，保持同步 API 不变；
 * 3. 写失败（含 Wasm localStorage 超限）记录日志并暴露 [storageWarning] 供 UI 提示。
 */
class LocalStore(private val fs: FileSystem, baseDir: String) {

    private companion object {
        /**
         * 多线程端写锁等待安全网，只用于「持锁线程异常退出」等极端场景。
         * 正常 30–50 协程并发远低于此值；重入由 owner token 精确判定，不依赖超时。
         */
        val WRITE_WAIT_TIMEOUT = 5_000.milliseconds
        /** 每 1024 次 CAS 检查一次时间，避免高频 Clock 调用拖慢正常并发。 */
        const val TIME_CHECK_INTERVAL = 1_024
    }

    private val dir = (baseDir + "/store").toPath()
    // encodeDefaults=true：保证 StoredPayload.version 即使等于默认值也会落盘，
    // 否则 kotlinx-serialization 默认省略默认值，迁移后的文件会再次被误判为 v1。
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false; encodeDefaults = true }

    // ---------- 内存状态 ----------
    private val _history = MutableStateFlow<List<MediaHistoryItem>>(emptyList())
    val history: StateFlow<List<MediaHistoryItem>> = _history.asStateFlow()

    private val _favorites = MutableStateFlow<List<MediaHistoryItem>>(emptyList())
    val favorites: StateFlow<List<MediaHistoryItem>> = _favorites.asStateFlow()

    private val _progress = MutableStateFlow<Map<String, Int>>(emptyMap())
    val progress: StateFlow<Map<String, Int>> = _progress.asStateFlow()

    private val _readerSettings = MutableStateFlow(ReaderSettings())
    val readerSettings: StateFlow<ReaderSettings> = _readerSettings.asStateFlow()

    private val _customSources = MutableStateFlow<List<ContentSource>>(emptyList())
    val customSources: StateFlow<List<ContentSource>> = _customSources.asStateFlow()

    private val _disabledSourceIds = MutableStateFlow<Set<String>>(emptySet())
    val disabledSourceIds: StateFlow<Set<String>> = _disabledSourceIds.asStateFlow()

    /** 最近的存储写失败提示；成功写入后自动清空。UI 侧在「我的」页展示。 */
    private val _storageWarning = MutableStateFlow<String?>(null)
    val storageWarning: StateFlow<String?> = _storageWarning.asStateFlow()

    /**
     * 跨端同步临界区（CAS 锁 + 重入/超时保护）。
     *
     * 为什么不直接用 `Mutex.lock()`：本类的公开方法全部是同步函数，且 commonMain 必须
     * 兼容 Wasm（无 runBlocking / 无 Thread）；把方法改成 suspend 会波及所有 UI 调用点。
     *
     * 重入保护分平台处理：
     * - WasmJs 是单线程事件循环，同步代码块内没有其他执行流能释放锁；CAS 失败只可能是
     *   同一调用栈重入（例如 updateReaderSettings 的 lambda 内又调用 addHistory），
     *   因此立即抛异常，绝不永久自旋；
     * - JVM 端用当前 Thread 对象作为 owner token：等待锁时若发现 owner 正是自己，
     *   说明同栈重入，立即失败；其他线程竞争则继续等待，不受协程数量影响，
     *   不会误伤正常高并发。仅保留 5 秒安全网防止持锁线程异常退出导致永久等待；
     * - Native 端无跨平台线程身份 API，正常并发永不误判，同栈重入由 5 秒安全网截断。
     *
     * 三种路径拿到锁后都在 finally 中无条件释放，异常路径也不会遗留锁。
     */
    private val writeGate = atomic(0)
    private val writeOwner = atomic<Any?>(null)

    private inline fun <T> guardedWrite(action: () -> T): T {
        if (!storeWriteSupportsParallelism) {
            // 单线程平台：CAS 失败 == 同栈重入，直接失败，避免事件循环永久卡死
            if (!writeGate.compareAndSet(0, 1)) failReentrantWrite()
        } else {
            val owner = currentWriteOwnerKey()
            val started = Clock.System.now()
            var spins = 0
            while (!writeGate.compareAndSet(0, 1)) {
                // owner 相同即同一执行流重入，精确判定；不同线程竞争继续等待，不设短超时
                if (writeOwner.value === owner) failReentrantWrite()
                spins++
                if (spins % TIME_CHECK_INTERVAL == 0 && Clock.System.now() - started >= WRITE_WAIT_TIMEOUT) {
                    failLockTimeout()
                }
            }
            writeOwner.value = owner
        }
        try {
            return action()
        } finally {
            // 先清 owner 再放 gate，避免后继等待者看到过期的持锁者
            writeOwner.value = null
            writeGate.value = 0
        }
    }

    /** 同栈重入：记录明确中文错误并以异常终止，便于调用方定位回调内重入。 */
    private fun failReentrantWrite(): Nothing {
        val message = "LocalStore 临界区不可重入：回调内不得再次调用存储写入方法"
        Log.e(message)
        throw IllegalStateException(message)
    }

    /** 仅用于持锁线程异常退出等极端场景，文案与同栈重入明确区分。 */
    private fun failLockTimeout(): Nothing {
        val message = "LocalStore 写锁等待超过 5 秒：持锁线程可能异常退出，请检查存储写入耗时"
        Log.e(message)
        throw IllegalStateException(message)
    }

    init {
        // QA R11 回归：目录创建失败也不能让构造函数抛出，降级为空状态并给出可见提示
        try {
            fs.createDirectories(dir)
        } catch (error: Exception) {
            Log.w("本地数据目录创建失败 dir=$dir", error)
            _storageWarning.value = "本地数据目录不可用：${error.message ?: error::class.simpleName}"
        }
        // 构造阶段单线程，无需加锁；load 内部会把 v1 数据迁移写回 v2
        _history.value = load<List<MediaHistoryItem>>("history.json") ?: emptyList()
        _favorites.value = load<List<MediaHistoryItem>>("favorites.json") ?: emptyList()
        _progress.value = load<Map<String, Int>>("progress.json") ?: emptyMap()
        _readerSettings.value = load<ReaderSettings>("reader.json") ?: ReaderSettings()
        _customSources.value = load<List<ContentSource>>("sources.json") ?: emptyList()
        _disabledSourceIds.value = load<DisabledSources>("disabled.json")?.disabled ?: emptySet()
    }

    // ---------- 历史 ----------
    fun addHistory(item: MediaHistoryItem) = guardedWrite {
        val list = listOf(item) + _history.value.filterNot {
            it.kind == item.kind && it.id == item.id && it.sourceId == item.sourceId
        }
        _history.value = list.take(200)
        save("history.json", _history.value)
    }

    fun clearHistory() = guardedWrite {
        _history.value = emptyList()
        save("history.json", _history.value)
    }

    // ---------- 收藏 ----------
    fun toggleFavorite(item: MediaHistoryItem) = guardedWrite {
        val exists = _favorites.value.any {
            it.kind == item.kind && it.id == item.id && it.sourceId == item.sourceId
        }
        _favorites.value = if (exists) {
            _favorites.value.filterNot {
                it.kind == item.kind && it.id == item.id && it.sourceId == item.sourceId
            }
        } else {
            listOf(item) + _favorites.value
        }
        save("favorites.json", _favorites.value)
    }

    fun isFavorite(item: MediaHistoryItem): Boolean =
        _favorites.value.any {
            it.kind == item.kind && it.id == item.id && it.sourceId == item.sourceId
        }

    // ---------- 阅读进度（key = novel|comic:sourceId:id） ----------
    fun setProgress(key: String, chapterIndex: Int) = guardedWrite {
        _progress.value = _progress.value + (key to chapterIndex)
        save("progress.json", _progress.value.mapValues { it.value })
    }

    fun getProgress(key: String): Int? = _progress.value[key]

    // ---------- 阅读器设置 ----------
    fun updateReaderSettings(update: (ReaderSettings) -> ReaderSettings) = guardedWrite {
        _readerSettings.value = update(_readerSettings.value)
        save("reader.json", _readerSettings.value)
    }

    // ---------- 自定义源 ----------
    fun addCustomSource(source: ContentSource) = guardedWrite {
        _customSources.value = listOf(source) + _customSources.value.filterNot { it.id == source.id }
        save("sources.json", _customSources.value)
    }

    fun removeCustomSource(sourceId: String) = guardedWrite {
        _customSources.value = _customSources.value.filterNot { it.id == sourceId }
        save("sources.json", _customSources.value)
    }

    // ---------- 内置源启停 ----------
    fun setSourceEnabled(sourceId: String, enabled: Boolean) = guardedWrite {
        _disabledSourceIds.value = if (enabled) {
            _disabledSourceIds.value - sourceId
        } else {
            _disabledSourceIds.value + sourceId
        }
        save("disabled.json", DisabledSources(_disabledSourceIds.value))
    }

    // ---------- 清缓存（演示：仅清空历史） ----------
    /** 直接写空历史，避免嵌套进入不可重入的 [guardedWrite]。 */
    fun clearAllData() = guardedWrite {
        _history.value = emptyList()
        save("history.json", _history.value)
    }

    // ---------- 持久化实现 ----------
    @Serializable
    private data class DisabledSources(val disabled: Set<String> = emptySet())

    private inline fun <reified T> load(name: String): T? {
        val path = dir / name
        return try {
            // QA R11 回归：exists/read 也属于 I/O，必须和解析一起兜底，
            // 否则单个坏文件会让 LocalStore 构造失败并导致 App 启动崩溃。
            if (!fs.exists(path)) return null
            val text = fs.read(path) { readUtf8() }
            // 裸 JSON 数组/对象在探针解析时失败或没有 version，一律视为 v1
            val version = runCatching { json.decodeFromString<VersionProbe>(text).version }
                .getOrNull() ?: LEGACY_SCHEMA_VERSION
            when {
                version > SCHEMA_VERSION -> {
                    Log.w("本地数据版本高于当前支持版本，已拒绝加载 name=$name version=$version current=$SCHEMA_VERSION")
                    null
                }
                version == SCHEMA_VERSION -> json.decodeFromString<StoredPayload<T>>(text).data
                else -> {
                    // v1 裸数据：读取后原地迁移为 v2 包装；迁移失败只告警，不影响本次读取
                    val legacy = json.decodeFromString<T>(text)
                    persist(name, StoredPayload(SCHEMA_VERSION, legacy), warnOnFailure = false)
                    legacy
                }
            }
        } catch (error: Exception) {
            // 保留 M1 原日志文案语义，补充失败上下文；UI 侧「我的」页可见
            Log.w("本地数据读取失败 name=$name path=$path", error)
            _storageWarning.value = "本地数据读取失败 name=$name：${error.message ?: error::class.simpleName}"
            null
        }
    }

    private inline fun <reified T> save(name: String, value: T) {
        persist(name, StoredPayload(SCHEMA_VERSION, value), warnOnFailure = true)
    }

    /** 统一落盘入口；失败时记录容量上下文并更新 UI 可见提示。 */
    private inline fun <reified T> persist(name: String, value: T, warnOnFailure: Boolean) {
        val path = dir / name
        try {
            fs.write(path, mustCreate = false) {
                writeUtf8(json.encodeToString(value))
            }
            if (warnOnFailure) _storageWarning.value = null
        } catch (error: Exception) {
            val message = "本地数据写入失败 name=$name path=$path（浏览器存储空间可能已满，请清理旧数据）"
            Log.e(message, error)
            if (warnOnFailure) {
                _storageWarning.value = "$message：${error.message ?: error::class.simpleName}"
            }
        }
    }
}
