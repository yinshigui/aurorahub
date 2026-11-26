package com.aurorahub.app.core.source

import com.aurorahub.app.core.source.model.ContentSource
import com.aurorahub.app.core.store.LocalStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.StateFlow

/**
 * 源管理：内置源 + 用户自定义源合并，按启用状态过滤。
 */
class SourceManager(private val store: LocalStore) {

    /** 全量源（含未启用的），UI 用于源管理页 */
    val sourcesFlow: Flow<List<ContentSource>> =
        combine(store.customSources, store.disabledSourceIds) { custom, disabled ->
            (BuiltinSources.all + custom).map { it.copy(enabled = it.enabled && it.id !in disabled) }
        }

    /** 当前可用的源 */
    fun enabledSources(): List<ContentSource> =
        (BuiltinSources.all + store.customSources.value).filter { it.enabled && it.id !in store.disabledSourceIds.value }

    fun byId(id: String): ContentSource? =
        (BuiltinSources.all + store.customSources.value).firstOrNull { it.id == id }

    fun setEnabled(sourceId: String, enabled: Boolean) = store.setSourceEnabled(sourceId, enabled)

    fun removeCustom(sourceId: String) = store.removeCustomSource(sourceId)

    // 各频道第一个可用源
    fun firstNovel(): ContentSource? = enabledSources().firstOrNull { it.novel != null }
    fun firstComic(): ContentSource? = enabledSources().firstOrNull { it.comic != null }
    fun firstVideo(): ContentSource? = enabledSources().firstOrNull { it.video != null }
    fun firstLive(): ContentSource? = enabledSources().firstOrNull { it.live != null }
}
