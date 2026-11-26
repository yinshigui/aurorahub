package com.aurorahub.app.core.store

import com.aurorahub.app.core.data.model.MediaHistoryItem
import com.aurorahub.app.core.data.model.ReaderSettings
import com.aurorahub.app.core.source.model.ContentSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path.Companion.toPath

/**
 * 本地存储：收藏 / 历史 / 阅读进度 / 阅读器设置 / 自定义源 / 源启停。
 * okio + kotlinx-serialization JSON 文件持久化，内存 StateFlow 供 UI 订阅。
 */
class LocalStore(private val fs: FileSystem, baseDir: String) {

    private val dir = (baseDir + "/store").toPath()
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false }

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

    init {
        fs.createDirectories(dir)
        _history.value = load<List<MediaHistoryItem>>("history.json") ?: emptyList()
        _favorites.value = load<List<MediaHistoryItem>>("favorites.json") ?: emptyList()
        _progress.value = load<Map<String, Int>>("progress.json") ?: emptyMap()
        _readerSettings.value = load<ReaderSettings>("reader.json") ?: ReaderSettings()
        _customSources.value = load<List<ContentSource>>("sources.json") ?: emptyList()
        _disabledSourceIds.value = load<DisabledSources>("disabled.json")?.disabled ?: emptySet()
    }

    // ---------- 历史 ----------
    fun addHistory(item: MediaHistoryItem) {
        val list = listOf(item) + _history.value.filterNot { it.kind == item.kind && it.id == item.id && it.sourceId == item.sourceId }
        _history.value = list.take(200)
        save("history.json", _history.value)
    }

    fun clearHistory() {
        _history.value = emptyList()
        save("history.json", _history.value)
    }

    // ---------- 收藏 ----------
    fun toggleFavorite(item: MediaHistoryItem) {
        val exists = _favorites.value.any { it.kind == item.kind && it.id == item.id && it.sourceId == item.sourceId }
        _favorites.value = if (exists) {
            _favorites.value.filterNot { it.kind == item.kind && it.id == item.id && it.sourceId == item.sourceId }
        } else {
            listOf(item) + _favorites.value
        }
        save("favorites.json", _favorites.value)
    }

    fun isFavorite(item: MediaHistoryItem): Boolean =
        _favorites.value.any { it.kind == item.kind && it.id == item.id && it.sourceId == item.sourceId }

    // ---------- 阅读进度（key = novel|comic:sourceId:id） ----------
    fun setProgress(key: String, chapterIndex: Int) {
        _progress.value = _progress.value + (key to chapterIndex)
        save("progress.json", _progress.value.mapValues { it.value })
    }

    fun getProgress(key: String): Int? = _progress.value[key]

    // ---------- 阅读器设置 ----------
    fun updateReaderSettings(update: (ReaderSettings) -> ReaderSettings) {
        _readerSettings.value = update(_readerSettings.value)
        save("reader.json", _readerSettings.value)
    }

    // ---------- 自定义源 ----------
    fun addCustomSource(source: ContentSource) {
        _customSources.value = listOf(source) + _customSources.value.filterNot { it.id == source.id }
        save("sources.json", _customSources.value)
    }

    fun removeCustomSource(sourceId: String) {
        _customSources.value = _customSources.value.filterNot { it.id == sourceId }
        save("sources.json", _customSources.value)
    }

    // ---------- 内置源启停 ----------
    fun setSourceEnabled(sourceId: String, enabled: Boolean) {
        _disabledSourceIds.value = if (enabled) _disabledSourceIds.value - sourceId else _disabledSourceIds.value + sourceId
        save("disabled.json", DisabledSources(_disabledSourceIds.value))
    }

    // ---------- 清缓存（演示：仅清空历史） ----------
    fun clearAllData() {
        clearHistory()
    }

    // ---------- 持久化实现 ----------
    @Serializable
    private data class DisabledSources(val disabled: Set<String> = emptySet())

    private inline fun <reified T> load(name: String): T? {
        val path = dir / name
        if (!fs.exists(path)) return null
        return runCatching { json.decodeFromString<T>(fs.read(path) { readUtf8() }) }.getOrNull()
    }

    private inline fun <reified T> save(name: String, value: T) {
        runCatching {
            val path = dir / name
            fs.write(path, mustCreate = false) {
                writeUtf8(json.encodeToString<T>(value))
            }
        }
    }
}
