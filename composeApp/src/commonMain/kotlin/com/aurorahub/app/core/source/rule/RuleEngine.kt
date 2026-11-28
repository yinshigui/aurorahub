package com.aurorahub.app.core.source.rule

import com.aurorahub.app.core.log.Log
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

        /** 源规则中的正则长度上限；超限直接拒绝，避免构造超长回溯表达式。 */
        const val MAX_REGEX_LENGTH: Int = 500

        /** 参与正则求值的文本长度上限；超出后截断并记录日志，避免超长输入放大回溯开销。 */
        const val MAX_INPUT_LENGTH: Int = 20_000

        /** 正则分组数量上限，额外的粗粒度 ReDoS 启发式。 */
        const val MAX_GROUP_COUNT: Int = 20

        /** 页码偏移模板固定正则，编译一次复用。 */
        private val PAGE_OFFSET_REGEX = Regex("\\{\\{page\\*(\\d+)\\}\\}")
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
            val jsonEl = runCatching { json.parseToJsonElement(trimmed) }
                .onFailure { Log.w("JSON 解析失败，回退 HTML 上下文 url=$url", it) }
                .getOrNull()
            if (jsonEl != null) Ctx(json = jsonEl, baseUrl = url)
            else Ctx(html = text, baseUrl = url)
        } else {
            Ctx(html = text, baseUrl = url)
        }
    }

    // ---------- 求值 ----------

    fun evalString(rule: String?, ctx: Ctx, vars: Map<String, String> = emptyMap()): String {
        if (rule.isNullOrBlank()) return ""
        // || 备选；分隔符只识别正则段之前的，正则里的 || 不会被误拆
        for (alt in splitTopLevel(rule, "||")) {
            val v = evalJoined(alt.trim(), ctx, vars)
            if (v.isNotBlank()) return v
        }
        return ""
    }

    /**
     * 在正则段之外切分分隔符。
     *
     * 旧实现直接 `rule.split("||")` / `split("&&")`，当 `##正则##` 内含 `||`/`&&`
     * （正则 alternation 的常见写法）时会把一条规则拆成多条，导致求值错乱。
     * 这里只切第一个 `##` 之前的分隔符，正则段整体保持原样。
     */
    private fun splitTopLevel(rule: String, delimiter: String): List<String> {
        val regexAt = rule.indexOf("##")
        val parts = mutableListOf<String>()
        var from = 0
        var at = rule.indexOf(delimiter, from)
        while (at >= 0 && (regexAt < 0 || at < regexAt)) {
            parts += rule.substring(from, at)
            from = at + delimiter.length
            at = rule.indexOf(delimiter, from)
        }
        parts += rule.substring(from)
        return parts
    }

    /** && 拼接 */
    private fun evalJoined(rule: String, ctx: Ctx, vars: Map<String, String>): String {
        val parts = splitTopLevel(rule, "&&")
        if (parts.size == 1) return evalWithRegex(rule, ctx, vars)
        return parts.mapNotNull { evalWithRegex(it.trim(), ctx, vars).takeIf { s -> s.isNotBlank() } }
            .joinToString("\n")
    }

    /**
     * 正则规则求值。
     *
     * 两种形式（M2/R05 修复）：
     * 1. `body##pattern`              提取首个匹配（有捕获组取组 1）；pattern 本身可含 `##`；
     * 2. `body##pattern##replacement##` 替换；末位 `##` 是终止符，pattern 与 replacement
     *    的分界线取「从右向左最后一个 ##」，因此 pattern 内含 `##` 也不会错位。
     *
     * 旧实现从左侧 `indexOf("##")` 连切两次，正则内含 `##` 时 pattern/replacement 会互换，
     * 这里改为「首分隔符定 body + 末分隔符定 pattern/replacement」的稳健解析。
     *
     * ReDoS 防护策略（commonMain 无正则超时 API）：
     * - 正则长度 ≤ [MAX_REGEX_LENGTH]，分组数 ≤ [MAX_GROUP_COUNT]；
     * - 拒绝「分组内含量词、分组外紧跟量词」的嵌套量词启发式（如 `(a+)+`、`(.*)*`）；
     * - 参与正则的文本截断到 [MAX_INPUT_LENGTH]；
     * - 编译失败沿用 M1 的 Log.w，不静默吞异常。
     */
    private fun evalWithRegex(rule: String, ctx: Ctx, vars: Map<String, String>): String {
        val idx = rule.indexOf("##")
        if (idx < 0) return evalBody(rule, ctx, vars)

        val body = rule.substring(0, idx)
        val rest = rule.substring(idx + 2)
        var base = evalBody(body, ctx, vars)
        if (base.length > MAX_INPUT_LENGTH) {
            Log.w("正则输入过长，已截断至 $MAX_INPUT_LENGTH 字符 rule=$rule")
            base = base.substring(0, MAX_INPUT_LENGTH)
        }

        // 替换形式必须以 ## 结尾；从右向左定位分隔符，正则内的 ## 不影响解析
        if (rest.endsWith("##")) {
            val withoutTail = rest.removeSuffix("##")
            val separator = withoutTail.lastIndexOf("##")
            if (separator >= 0) {
                val pattern = withoutTail.substring(0, separator)
                val replacement = withoutTail.substring(separator + 2)
                val regex = compileSafeRegex(pattern, rule, "正则替换规则编译失败 rule=$rule")
                    ?: return ""
                return base.replace(regex, replacement)
            }
        }

        // 提取形式：rest 整体是正则（其中可含 ##）
        val regex = compileSafeRegex(rest, rule, "正则规则编译失败 rule=$rule") ?: return ""
        val match = regex.find(base) ?: return ""
        return match.groupValues.getOrElse(1) { match.value }
    }

    /** 编译来自不可信源规则的正则；危险模式与超长规则直接拒绝并记录日志。 */
    private fun compileSafeRegex(pattern: String, rule: String, compileFailureMessage: String): Regex? {
        if (pattern.isBlank()) return null
        if (pattern.length > MAX_REGEX_LENGTH) {
            Log.w("正则规则过长被拒绝（潜在 ReDoS） length=${pattern.length} rule=$rule")
            return null
        }
        if (pattern.count { it == '(' } > MAX_GROUP_COUNT || hasDangerousQuantifier(pattern)) {
            Log.w("正则含嵌套量词或过多分组，被拒绝（潜在 ReDoS） rule=$rule")
            return null
        }
        // 源规则中的正则不可信，IllegalArgumentException 需留痕而非静默返回空（M1 日志链保留）
        return runCatching { Regex(pattern) }
            .onFailure { Log.w(compileFailureMessage, it) }
            .getOrNull()
    }

    /**
     * 危险模式启发式：若某个 `)` 后紧跟 `+`/`*`/`{`，且其匹配的 `(` 内已经出现量词，
     * 则视为嵌套量词。可拦截 `(a+)+`、`(.*)*`、`((a|b)+)*` 等典型指数回溯模式。
     */
    private fun hasDangerousQuantifier(pattern: String): Boolean {
        for (i in pattern.indices) {
            if (pattern[i] != ')') continue
            val next = pattern.getOrNull(i + 1) ?: continue
            if (next != '+' && next != '*' && next != '{') continue

            var depth = 0
            for (j in i - 1 downTo 0) {
                when (pattern[j]) {
                    ')' -> depth++
                    '(' -> {
                        if (depth == 0) {
                            val inner = pattern.substring(j + 1, i)
                            if (inner.any { c -> c == '+' || c == '*' || c == '}' }) return true
                            break
                        }
                        depth--
                    }
                }
            }
        }
        return false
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
        for (alt in splitTopLevel(rule, "||")) {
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
        for (alt in splitTopLevel(rule, "||")) {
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
        url = url.replace(PAGE_OFFSET_REGEX) { m ->
            val n = m.groupValues[1].toIntOrNull() ?: 0
            (((vars["page"]?.toIntOrNull() ?: 1) - 1) * n).toString()
        }
        return url
    }
}
