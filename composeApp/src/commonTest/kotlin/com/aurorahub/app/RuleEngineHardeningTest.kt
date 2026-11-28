package com.aurorahub.app

import com.aurorahub.app.core.network.Http
import com.aurorahub.app.core.source.rule.JsonPathLite
import com.aurorahub.app.core.source.rule.RuleEngine
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * R05 规则引擎加固测试（commonTest）。
 *
 * 覆盖：`##` 切分边界、来自不可信源规则的 ReDoS 防护、畸形 JSON/HTML、
 * 超长规则/超长输入，以及 JsonPathLite 过滤/递归能力的评估结论。
 */
class RuleEngineHardeningTest {

    private val engine = RuleEngine(Http())

    private fun jsonCtx(json: String) = RuleEngine.Ctx(json = Json.parseToJsonElement(json))

    // ---------- ## 切分 ----------

    @Test
    fun `正则内含双井号时提取不错乱`() {
        val ctx = jsonCtx("""{"text":"a##b 尾段"}""")
        // rest = "a##b"：提取形式应以整个 rest 作为正则
        assertEquals("a##b", engine.evalString("$.text##a##b", ctx))
    }

    @Test
    fun `正则内含双井号时替换不错乱`() {
        val ctx = jsonCtx("""{"text":"a##b"}""")
        // 末位 ## 是终止符；pattern 与 replacement 的边界取倒数第二个 ##
        assertEquals("X", engine.evalString("$.text##a##b##X##", ctx))
    }

    @Test
    fun `替换形式支持空替换与引号正则`() {
        val html = """<div class="quote"><span>“世界自有其理”</span></div>"""
        val ctx = RuleEngine.Ctx(html = html, baseUrl = "http://q.test")
        assertEquals("世界自有其理", engine.evalString("class.quote@tag.span@text##[“”]####", ctx))
    }

    @Test
    fun `正则中的或运算符不被当成备选分隔符`() {
        val ctx = jsonCtx("""{"text":"foo"}""")
        // 旧实现会在 ## 之后继续 split("||")，导致正则被拆坏
        assertEquals("foo", engine.evalString("$.text##foo||bar", ctx))
    }

    @Test
    fun `备选规则仍然生效`() {
        val ctx = jsonCtx("""{"empty":""}""")
        assertEquals("兜底", engine.evalString("$.empty||兜底", ctx))
    }

    // ---------- ReDoS 防护 ----------

    @Test
    fun `嵌套量词模式被拒绝`() {
        val ctx = jsonCtx("""{"text":"aaaaaaaaaaaaaaaaaaaaab"}""")
        assertEquals("", engine.evalString("$.text##(a+)+b", ctx))
        assertEquals("", engine.evalString("$.text##(.*)*b", ctx))
    }

    @Test
    fun `超长正则被拒绝`() {
        val ctx = jsonCtx("""{"text":"abc"}""")
        val tooLong = "a".repeat(RuleEngine.MAX_REGEX_LENGTH + 1)
        assertEquals("", engine.evalString("$.text##$tooLong", ctx))
    }

    @Test
    fun `超长输入被截断后不抛异常`() {
        val longText = "开头" + "a".repeat(RuleEngine.MAX_INPUT_LENGTH)
        val ctx = RuleEngine.Ctx(json = Json.parseToJsonElement("""{"text":"$longText"}"""))
        // 安全模式必须仍能求值，且不会因超长输入耗时失控
        assertEquals("开头", engine.evalString("$.text##^开头", ctx))
    }

    @Test
    fun `非法正则返回空并记录编译失败日志路径`() {
        val ctx = jsonCtx("""{"text":"abc"}""")
        assertEquals("", engine.evalString("$.text##[", ctx))
        assertEquals("", engine.evalString("$.text##[##X##", ctx))
    }

    // ---------- 异常输入 / 畸形数据 ----------

    @Test
    fun `畸形JSON回退到HTML上下文而不抛出`() {
        val ctx = engine.ctxFrom("{ not json", "https://example.test/broken")
        assertTrue(ctx.json == null)
        assertTrue(ctx.element != null)
        assertEquals("https://example.test/broken", ctx.baseUrl)
    }

    @Test
    fun `畸形HTML与空规则安全降级`() {
        val ctx = RuleEngine.Ctx(html = "<div><span>未闭合", baseUrl = "http://x.test")
        assertEquals("", engine.evalString(null, ctx))
        assertEquals("", engine.evalString("", ctx))
        assertTrue(engine.evalNodes("css:.nope", ctx).isEmpty())
    }

    @Test
    fun `模板缺少右花括号时保留原文`() {
        val ctx = jsonCtx("""{"id":7}""")
        assertEquals("前缀{{$.id", engine.evalString("前缀{{$.id", ctx))
    }

    // ---------- JsonPathLite 能力评估结论 ----------

    /**
     * 结论：当前 JsonPathLite 仅支持字段/索引/`[*]`，不支持过滤与递归下降。
     * - 过滤表达式 `[?(@.id==2)]` 会被 tokenize 降级为 `All`（返回全部元素）；
     * - `..` 递归下降被当作普通字段分隔符，只在同一层级查找。
     * 因此内置源规则没有使用这两种语法；本期不实现完整 JSONPath，
     * 若后续自定义源需要过滤，应在规则中用 `##正则##` 后处理或另立任务。
     */
    @Test
    fun `JsonPathLite过滤与递归不支持降级行为记录`() {
        val root = Json.parseToJsonElement(
            """{"items":[{"id":1},{"id":2}],"a":{"b":1,"c":{"b":2}}}""",
        )
        val filterResult = JsonPathLite.query(root, "$.items[?(@.id==2)]")
        assertEquals(2, filterResult.size, "过滤语法当前降级为 [*]，不是真正的过滤")

        val recursiveResult = JsonPathLite.query(root, "$.a..b")
        assertEquals(1, recursiveResult.size, "递归下降当前只取一层")
        assertEquals("1", JsonPathLite.str(recursiveResult.firstOrNull()))
    }
}
