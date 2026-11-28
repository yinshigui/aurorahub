package com.aurorahub.app.core.data

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock
import kotlin.time.Duration

/**
 * 线程安全的带 TTL + 容量上限的内存缓存（KMP commonMain 可用）。
 *
 * 实现选型说明：
 * - commonMain 没有 `java.util.concurrent.ConcurrentHashMap`，`@Synchronized` 在非 JVM 目标
 *   语义不稳定；因此选用 `kotlinx-coroutines-core` 的 [Mutex] 配合普通 `LinkedHashMap`，
 *   所有读写都在同一把锁内完成，Android / Desktop / iOS / WasmJs 行为一致。
 * - 读操作属于 `suspend`：仓储的 explore/detail/toc/pages 本来就是 suspend 函数，
 *   调用点无需引入额外线程模型。
 * - 过期条目在 get/snapshot/put 时惰性清理；put 后按 LRU（最近访问时间）淘汰，
 *   保证容量恒定在设定上限内。
 *
 * @param V 缓存值类型
 * @property ttl 条目存活时长
 * @property maxEntries 容量上限，实际取值不小于 [CachePolicy.MIN_MAX_ENTRIES]
 * @property nowMillisProvider 可注入的毫秒时间戳来源，便于测试；默认系统时钟。
 *   用函数而非 Clock 子类，是因为部分 KMP 目标的 Clock 不可被继承。
 */
class TtlCache<V>(
    private val ttl: Duration = CachePolicy.DEFAULT_TTL,
    maxEntries: Int = CachePolicy.DEFAULT_MAX_ENTRIES,
    private val nowMillisProvider: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {

    private val capacity: Int = maxEntries.coerceAtLeast(CachePolicy.MIN_MAX_ENTRIES)
    private val mutex = Mutex()
    private val entries = LinkedHashMap<String, Entry<V>>()

    /** 单调递增的访问序号：毫秒时钟分辨率不足时仍可稳定判定 LRU。 */
    private var accessSequence: Long = 0L

    private data class Entry<V>(
        val value: V,
        val expiresAtMillis: Long,
        val lastAccess: Long,
    )

    /** 读取缓存；命中时刷新 LRU 时间戳，过期或不存在返回 null。 */
    suspend fun get(key: String): V? = mutex.withLock {
        val now = nowMillis()
        val entry = entries[key] ?: return@withLock null
        if (now >= entry.expiresAtMillis) {
            entries.remove(key)
            return@withLock null
        }
        val refreshed = entry.copy(lastAccess = ++accessSequence)
        entries[key] = refreshed
        refreshed.value
    }

    /** 写入缓存并立刻执行过期清理与 LRU 容量淘汰。 */
    suspend fun put(key: String, value: V) {
        mutex.withLock {
            val now = nowMillis()
            entries[key] = Entry(
                value = value,
                expiresAtMillis = now + ttl.inWholeMilliseconds,
                lastAccess = ++accessSequence,
            )
            evictExpiredLocked(now)
            while (entries.size > capacity) {
                val oldestKey = entries.entries.minByOrNull { it.value.lastAccess }?.key ?: break
                entries.remove(oldestKey)
            }
        }
    }

    /** 返回当前有效值的快照（会清理过期条目），顺序不保证。 */
    suspend fun snapshot(): List<V> = mutex.withLock {
        evictExpiredLocked(nowMillis())
        entries.values.map { it.value }
    }

    /** 当前有效条目数；测试容量淘汰时使用。 */
    suspend fun size(): Int = snapshot().size

    /** 清空缓存；切换源或用户强制刷新时可调用。 */
    suspend fun clear() {
        mutex.withLock { entries.clear() }
    }

    private fun nowMillis(): Long = nowMillisProvider()

    private fun evictExpiredLocked(now: Long) {
        val expired = entries.entries.filter { now >= it.value.expiresAtMillis }.map { it.key }
        expired.forEach { entries.remove(it) }
    }
}
