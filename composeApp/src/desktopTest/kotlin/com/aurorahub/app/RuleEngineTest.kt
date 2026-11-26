package com.aurorahub.app

import com.aurorahub.app.core.network.Http
import com.aurorahub.app.core.network.UrlResolver
import com.aurorahub.app.core.source.rule.JsonPathLite
import com.aurorahub.app.core.source.rule.RuleEngine
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RuleEngineTest {

    private val engine = RuleEngine(Http())

    private fun jsonCtx(json: String, baseUrl: String = "https://example.com") =
        RuleEngine.Ctx(json = Json.parseToJsonElement(json), baseUrl = baseUrl)

    // ---------- JsonPathLite ----------

    @Test
    fun jsonPathSimple() {
        val el = Json.parseToJsonElement("""{"a":{"b":"hello"}}""")
        val r = JsonPathLite.query(el, "$.a.b")
        assertEquals("hello", JsonPathLite.str(r.firstOrNull()))
    }

    @Test
    fun jsonPathArrayAll() {
        val el = Json.parseToJsonElement("""{"quotes":[{"id":1,"author":"A"},{"id":2,"author":"B"}]}""")
        val nodes = JsonPathLite.query(el, "$.quotes[*]")
        assertEquals(2, nodes.size)
        assertEquals("B", JsonPathLite.str(JsonPathLite.query(nodes[1], "$.author").firstOrNull()))
    }

    // ---------- 字符串规则 ----------

    @Test
    fun evalStringJsonField() {
        val ctx = jsonCtx("""{"author":"鲁迅","quote":"横眉冷对千夫指"}""")
        assertEquals("鲁迅", engine.evalString("$.author", ctx))
    }

    @Test
    fun evalStringFallback() {
        val ctx = jsonCtx("""{"a":""}""")
        assertEquals("fallback", engine.evalString("$.a||fallback", ctx))
    }

    @Test
    fun evalStringTemplate() {
        val ctx = jsonCtx("""{"id":42}""")
        val url = engine.evalString("https://dummyjson.com/quotes/{{$.id}}", ctx)
        assertEquals("https://dummyjson.com/quotes/42", url)
    }

    @Test
    fun evalStringRegexReplace() {
        // ##pattern##replacement## —— 去除中文引号
        val html = """<div class="quote"><span class="text">“世界自有其理”</span></div>"""
        val ctx = RuleEngine.Ctx(html = html, baseUrl = "http://q.test")
        val v = engine.evalString("class.quote@tag.span@text##[“”]####", ctx)
        assertEquals("世界自有其理", v)
    }

    @Test
    fun evalStringRegexExtract() {
        val ctx = jsonCtx("""{"info":"共 42 章"}""")
        val v = engine.evalString("$.info##\\d+", ctx)
        assertEquals("42", v)
    }

    @Test
    fun evalStringConcat() {
        val ctx = jsonCtx("""{"a":"A","b":"B"}""")
        assertEquals("A\nB", engine.evalString("$.a&&$.b", ctx))
    }

    // ---------- 列表规则 ----------

    @Test
    fun evalNodesHtml() {
        val html = """
            <div>
              <div class="item"><span>一</span></div>
              <div class="item"><span>二</span></div>
              <div class="item"><span>三</span></div>
            </div>
        """.trimIndent()
        val ctx = RuleEngine.Ctx(html = html, baseUrl = "http://q.test")
        val nodes = engine.evalNodes("css:div.item", ctx)
        assertEquals(3, nodes.size)
    }

    @Test
    fun evalStringsWithFinalOp() {
        val html = """
            <div class="gallery">
              <div class="image_container"><img src="/a.jpg"/></div>
              <div class="image_container"><img src="/b.jpg"/></div>
            </div>
        """.trimIndent()
        val ctx = RuleEngine.Ctx(html = html, baseUrl = "http://site.test/page/")
        val urls = engine.evalStrings("css:div.image_container img@src", ctx)
        assertEquals(listOf("http://site.test/a.jpg", "http://site.test/b.jpg"), urls)
    }

    @Test
    fun evalStringsWithOpPerNode() {
        val html = """
            <div class="list">
              <h3><a href="/book/1" title="第一本书">链接一</a></h3>
              <h3><a href="/book/2" title="第二本书">链接二</a></h3>
            </div>
        """.trimIndent()
        val ctx = RuleEngine.Ctx(html = html, baseUrl = "http://site.test/")
        // css: 全选 + 最终操作逐节点求值
        val titles = engine.evalStrings("css:div.list h3 a@attr.title", ctx)
        assertEquals(listOf("第一本书", "第二本书"), titles)
        // 链式规则默认取第一个匹配
        val first = engine.evalString("class.list@tag.h3@tag.a@attr.title", ctx)
        assertEquals("第一本书", first)
    }

    @Test
    fun evalNodesJsonList() {
        val ctx = jsonCtx("""{"videos":[{"name":"甲"},{"name":"乙"},{"name":"丙"}]}""")
        val nodes = engine.evalNodes("$.videos[*]", ctx)
        assertEquals(3, nodes.size)
        assertEquals("乙", engine.evalString("$.name", nodes[1]))
    }

    // ---------- URL ----------

    @Test
    fun buildUrlPlaceholders() {
        val url = engine.buildUrl("http://x.test/search?q={{key}}&page={{page}}", mapOf("key" to "小说", "page" to "2"))
        assertTrue(url.contains("q=小说"))
        assertTrue(url.contains("page=2"))
    }

    @Test
    fun buildUrlPageOffset() {
        val url = engine.buildUrl("http://x.test/list,{{page*20}},1.html", mapOf("page" to "3"))
        assertTrue(url.contains(",40,"))
    }

    @Test
    fun evalUrlAbsolutize() {
        val html = """<div class="q"><a href="/author/Einstein">关于作者</a></div>"""
        val ctx = RuleEngine.Ctx(html = html, baseUrl = "http://quotes.test/")
        val v = engine.evalUrl("class.q@tag.a@href", ctx)
        assertEquals("http://quotes.test/author/Einstein", v)
    }
}

class UrlResolverTest {

    @Test
    fun resolveRelative() {
        assertEquals("http://a.test/page/img/x.jpg", UrlResolver.resolve("http://a.test/page/index.html", "img/x.jpg"))
        assertEquals("http://a.test/other", UrlResolver.resolve("http://a.test/page/index.html", "/other"))
        assertEquals("https://b.test/full", UrlResolver.resolve("http://a.test/", "https://b.test/full"))
        assertEquals("http://a.test/page/index.html", UrlResolver.resolve("http://a.test/page/index.html", ""))
        assertEquals("http://a.test/page/root", UrlResolver.resolve("http://a.test/page/x/y.html", "../root"))
    }
}
