package com.aurorahub.app.core.source

import com.aurorahub.app.core.log.Log
import com.aurorahub.app.core.source.model.ContentSource
import com.aurorahub.app.core.source.rule.SourceValidator
import com.aurorahub.app.core.store.LocalStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

/**
 * 源管理：内置源 + 用户自定义源合并，按启用状态过滤。
 */
class SourceManager(private val store: LocalStore) {

    private val json = Json { ignoreUnknownKeys = true }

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

    // ---------- M3/R09：新增 / 编辑 / 导入 / 校验 ----------

    /** 保存新增或编辑后的自定义源；id 相同则覆盖。 */
    fun saveCustom(source: ContentSource) = store.addCustomSource(source)

    /** 从 JSON 文本导入源配置，失败时记录日志并返回 null。 */
    fun parseSource(text: String): ContentSource? = runCatching {
        json.decodeFromString<ContentSource>(text)
    }.onFailure { Log.w("自定义源 JSON 解析失败", it) }.getOrNull()

    /** 规则静态校验，供 UI 的「校验规则」按钮使用。 */
    fun validate(source: ContentSource): SourceValidator.ValidationResult = SourceValidator.validate(source)

    /** 为自定义源生成稳定 ID；编辑已有源时保持原 ID 不变。 */
    fun customId(name: String): String {
        val suffix = name.hashCode().let { if (it < 0) "n${-it}" else "$it" }
        return "custom_$suffix"
    }

    // 各频道第一个可用源
    fun firstNovel(): ContentSource? = enabledSources().firstOrNull { it.novel != null }
    fun firstComic(): ContentSource? = enabledSources().firstOrNull { it.comic != null }
    fun firstVideo(): ContentSource? = enabledSources().firstOrNull { it.video != null }
    fun firstLive(): ContentSource? = enabledSources().firstOrNull { it.live != null }
}
