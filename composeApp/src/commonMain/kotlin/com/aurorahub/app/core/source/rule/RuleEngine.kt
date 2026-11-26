package com.aurorahub.app.core.source.rule

import com.aurorahub.app.core.network.Http
import com.aurorahub.app.core.network.UrlResolver
import com.aurorahub.app.core.network.decodeBytes
import com.fleeksoft.ksoup.nodes.Element
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/**
 * 规则引擎：在 JSON/HTML 上下文中求值字符串规则。
 *
 * 语法（legado 兼容子集）：
 *  - `$.a.b[*].c`      JSONPath-lite
 *  - `css:sel@text` / `class.x@tag.y@href`   HTML 链式规则（最后一段为最终操作）
 *  - `##正则##`        提取首个匹配（有捕获组取组1）；`##正则##替换##` 替换
 *  - `{{内嵌规则}}`     模板内嵌求值；`{{baseUrl}}`、`{{key}}`、`{{page}}`、`{{page*N}}` 特殊键
 *  - `A || B`          备选，先非空者生效；`A && B` 结果以换行拼接
 */
class RuleEngine(private val http: Http) {

    data class Ctx(
        val element: Element? = null,
        val json: JsonElement? = null,
        val baseUrl: String = "",
    ) {
        constructor(html: String, baseUrl: String) : this(element = HtmlSelect.parse(html), baseUrl = baseUrl)
    }

    companion object {
        val json = Json { ignoreUnknownKeys = true; isLenient = true }
    }

    /** 抓取并构造上下文（自动识别 JSON / HTML） */
    suspend fun fetchCtx(url: String, charset: String, referer: String? = null): Ctx {
        val bytes = http.getBytes(url, referer)
        val text = decodeBytes(bytes, charset)
        return ctxFrom(text, url)
    }

    fun ctxFrom(text: String, url: String): Ctx {
        val trimmed = text.trimStart()
        return if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            val jsonEl = runCatching { json.parseToJsonElement(trimmed) }.getOrNull()
            if (jsonEl != null) Ctx(json = jsonEl, baseUrl = url)
            else Ctx(html = text, baseUrl = url)
        } else {
            Ctx(html = text, baseUrl = url)
        }
    }

    // ---------- 求值 ----------

    fun evalString(rule: String?, ctx: Ctx, vars: Map<String, String> = emptyMap()): String {
        if (rule.isNullOrBlank()) return ""
        // || 备选
        for (alt in rule.split("||")) {
            val v = evalJoined(alt.trim(), ctx, vars)
            if (v.isNotBlank()) return v
        }
        return ""
    }

    /** && 拼接 */
    private fun evalJoined(rule: String, ctx: Ctx, vars: Map<String, String>): String {
        if (!rule.contains("&&")) return evalWithRegex(rule, ctx, vars)
        return rule.split("&&")
            .mapNotNull { evalWithRegex(it.trim(), ctx, vars).takeIf { s -> s.isNotBlank() } }
            .joinToString("\n")
    }

    private fun evalWithRegex(rule: String, ctx: Ctx, vars: Map<String, String>): String {
        val idx = rule.indexOf("##")
        if (idx < 0) return evalBody(rule, ctx, vars)
        val body = rule.substring(0, idx)
        val rest = rule.substring(idx + 2)
        val base = evalBody(body, ctx, vars)
        // 形式1: pattern##   形式2: pattern##replacement##
        val first = rest.indexOf("##")
        if (first < 0) {
            // 提取首个匹配
            val m = Regex(rest).find(base) ?: return ""
            return m.groupValues.getOrElse(1) { m.value }
        }
        val pattern = rest.substring(0, first)
        val replacement = rest.substring(first + 2).removeSuffix("##")
        return base.replace(Regex(pattern), replacement)
    }

    private fun evalBody(rule: String, ctx: Ctx, vars: Map<String, String>): String {
        if (rule.isBlank()) return ""
        if (rule.contains("{{")) return evalTemplate(rule, ctx, vars)
        return evalPlain(rule, ctx, vars)
    }

    private fun evalPlain(rule: String, ctx: Ctx, vars: Map<String, String>): String {
        // 特殊变量
        vars[rule]?.let { return it }
        // JSON 路径
        if (rule.startsWith("$") || rule.startsWith(".")) {
            if (ctx.json != null) {
                return JsonPathLite.str(JsonPathLite.query(ctx.json, rule).firstOrNull())
            }
            return ""
        }
        // HTML 链式
        if (rule.startsWith("css:") || rule.startsWith("class.") || rule.startsWith("id.") ||
            rule.startsWith("tag.") || rule.contains("@")
        ) {
            val el = ctx.element ?: return ""
            val steps = rule.split("@")
            val selectorSteps = steps.dropLast(1)
            val lastStep = steps.last()
            val elements = if (selectorSteps.isEmpty()) listOf(el) else HtmlSelect.select(el, selectorSteps)
            val first = elements.firstOrNull() ?: return ""
            return HtmlSelect.evaluate(first, lastStep, ctx.baseUrl).trim()
        }
        // 字面量
        return rule
    }

    private fun evalTemplate(rule: String, ctx: Ctx, vars: Map<String, String>): String {
        val sb = StringBuilder()
        var i = 0
        while (i < rule.length) {
            val open = rule.indexOf("{{", i)
            if (open < 0) {
                sb.append(rule.substring(i))
                break
            }
            sb.append(rule.substring(i, open))
            val close = rule.indexOf("}}", open)
            if (close < 0) {
                sb.append(rule.substring(open))
                break
            }
            val inner = rule.substring(open + 2, close).trim()
            sb.append(evalVar(inner, ctx, vars))
            i = close + 2
        }
        return sb.toString()
    }

    private fun evalVar(inner: String, ctx: Ctx, vars: Map<String, String>): String {
        vars[inner]?.let { return it }
        return when (inner) {
            "baseUrl" -> ctx.baseUrl
            else -> evalPlain(inner, ctx, vars)
        }
    }

    // ---------- 列表求值 ----------

    /** 拆分规则末尾的最终操作：`css:img@src` → (css:img, src)；末段为选择器时返回 (rule, null) */
    private fun splitOp(rule: String): Pair<String, String?> {
        val parts = rule.split("@")
        if (parts.size < 2) return rule to null
        val last = parts.last()
        return if (isSelectorStep(last)) rule to null
        else parts.dropLast(1).joinToString("@") to last
    }

    private fun isSelectorStep(step: String): Boolean =
        step.startsWith("css:") || step.startsWith("class.") || step.startsWith("id.") ||
            step.startsWith("tag.") || step == "children"

    /** 将规则求值为若干节点上下文（用于列表项遍历） */
    fun evalNodes(rule: String?, ctx: Ctx): List<Ctx> {
        if (rule.isNullOrBlank()) return emptyList()
        for (alt in rule.split("||")) {
            val nodes = evalNodesPlain(alt.trim(), ctx)
            if (nodes.isNotEmpty()) return nodes
        }
        return emptyList()
    }

    private fun evalNodesPlain(rule: String, ctx: Ctx): List<Ctx> {
        if (rule.contains("{{")) {
            // 模板产生 URL 的场景不用于列表；仅字面量列表
            return emptyList()
        }
        // JSON
        if (rule.startsWith("$") || rule.startsWith(".")) {
            if (ctx.json != null) {
                return JsonPathLite.query(ctx.json, rule).map { Ctx(json = it, baseUrl = ctx.baseUrl) }
            }
            return emptyList()
        }
        // HTML
        if (rule.startsWith("css:") || rule.startsWith("class.") || rule.startsWith("id.") ||
            rule.startsWith("tag.") || rule.contains("@")
        ) {
            val el = ctx.element ?: return emptyList()
            val (selector, _) = splitOp(rule)
            val nodes = HtmlSelect.select(el, selector.split("@").ifEmpty { listOf("children") })
            return nodes.map { Ctx(element = it, baseUrl = ctx.baseUrl) }
        }
        return emptyList()
    }

    /** 规则求值为字符串列表（正文段落 / 页图地址等） */
    fun evalStrings(rule: String?, ctx: Ctx, vars: Map<String, String> = emptyMap()): List<String> {
        if (rule.isNullOrBlank()) return emptyList()
        for (alt in rule.split("||")) {
            val list = evalStringsAlt(alt.trim(), ctx, vars)
            if (list.isNotEmpty()) return list
        }
        return emptyList()
    }

    private fun evalStringsAlt(rule: String, ctx: Ctx, vars: Map<String, String>): List<String> {
        val (selector, op) = splitOp(rule)
        if (op != null) {
            // 带最终操作：逐节点求值（元素取选择器操作，JSON 取原始值）
            val nodes = evalNodes(selector, ctx)
            return nodes.mapNotNull { n ->
                n.element?.let { HtmlSelect.evaluate(it, op, n.baseUrl) }
                    ?: n.json?.let { JsonPathLite.str(it) }
            }.filter { it.isNotBlank() }
        }
        val nodes = evalNodes(rule, ctx)
        if (nodes.isNotEmpty()) return nodes.mapNotNull { nodeValue(it) }.filter { it.isNotBlank() }
        // 规则自带最终操作或为 json 单值：整条求值后按行拆分
        val v = evalString(rule, ctx, vars)
        return v.split('\n').map { it.trim() }.filter { it.isNotBlank() }
    }

    private fun nodeValue(ctx: Ctx): String? {
        ctx.json?.let { return JsonPathLite.str(it) }
        ctx.element?.let { return it.text() }
        return null
    }

    /** 列表项内对"链接型"规则求值并绝对化 */
    fun evalUrl(rule: String?, ctx: Ctx, vars: Map<String, String> = emptyMap()): String {
        val v = evalString(rule, ctx, vars)
        if (v.isBlank() || v.startsWith("http") || v.startsWith("data:")) return v
        return UrlResolver.resolve(ctx.baseUrl, v)
    }

    /** 搜索/分页 URL 模板展开 */
    fun buildUrl(template: String, vars: Map<String, String>): String {
        var url = template
        for ((k, v) in vars) url = url.replace("{{$k}}", v)
        // {{page*N}} 形式
        url = url.replace(Regex("\\{\\{page\\*(\\d+)\\}\\}")) { m ->
            val n = m.groupValues[1].toIntOrNull() ?: 0
            (((vars["page"]?.toIntOrNull() ?: 1) - 1) * n).toString()
        }
        return url
    }
}
