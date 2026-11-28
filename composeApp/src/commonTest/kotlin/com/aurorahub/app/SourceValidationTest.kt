package com.aurorahub.app

import com.aurorahub.app.core.source.BuiltinSources
import com.aurorahub.app.core.source.SourceManager
import com.aurorahub.app.core.source.model.ContentSource
import com.aurorahub.app.core.source.model.ExploreGroup
import com.aurorahub.app.core.source.model.RuleSet
import com.aurorahub.app.core.source.model.VideoSource
import com.aurorahub.app.core.source.rule.SourceValidator
import com.aurorahub.app.core.store.LocalStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** M3/R09：新增源的规则校验与合规标注单测。 */
class SourceValidationTest {

    private fun customSource(rule: String = "$.items[*]", note: String = "自定义源 · 测试授权"): ContentSource =
        ContentSource(
            id = "custom_validation_test",
            name = "测试源",
            baseUrl = "https://example.test",
            complianceNote = note,
            video = VideoSource(
                explores = listOf(ExploreGroup("默认分组", "https://example.test/list", RuleSet(list = rule, name = "$.name"))),
            ),
        )

    @Test
    fun `内置源全部标注演示用途且通过校验`() {
        assertTrue(BuiltinSources.all.isNotEmpty())
        BuiltinSources.all.forEach { source ->
            assertTrue(source.complianceNote.contains("演示用途"), "${source.name} 应标注演示用途")
            val result = SourceValidator.validate(source)
            assertTrue(result.ok, "${source.name} 应通过校验：${result.summary}")
        }
    }

    @Test
    fun `合法自定义源通过校验`() {
        val result = SourceValidator.validate(customSource())
        assertTrue(result.ok, result.summary)
        assertEquals(emptyList(), result.issues)
    }

    @Test
    fun `缺少合规标注或列表规则时校验失败`() {
        val noNote = SourceValidator.validate(customSource(note = ""))
        assertFalse(noNote.ok)
        assertTrue(noNote.issues.any { it.contains("合规") })

        val noRule = SourceValidator.validate(customSource(rule = ""))
        assertFalse(noRule.ok)
        assertTrue(noRule.issues.any { it.contains("列表规则") })
    }

    @Test
    fun `危险正则被拒绝且给出ReDoS提示`() {
        val result = SourceValidator.validate(customSource(rule = "$.items[*]##(a+)+"))
        assertFalse(result.ok)
        assertTrue(result.issues.any { it.contains("ReDoS") }, result.summary)
    }

    @Test
    fun `源管理可以解析并保存导入的JSON规则`() {
        val store = LocalStore(TestMemoryFileSystem(), "build/test-fixtures/source-import")
        val manager = SourceManager(store)
        val json = """
            {"id":"custom_imported","name":"导入源","baseUrl":"https://example.test","charset":"UTF-8","complianceNote":"测试授权","video":{"explores":[{"name":"默认分组","url":"https://example.test/list","rules":{"list":"$.items[*]","name":"$.name"}}]}}
        """.trimIndent()
        val parsed = manager.parseSource(json)
        assertNotNull(parsed)
        assertEquals("导入源", parsed.name)
        assertTrue(manager.validate(parsed).ok)
        manager.saveCustom(parsed)
        assertNotNull(manager.byId("custom_imported"))
    }
}
