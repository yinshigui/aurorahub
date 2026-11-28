package com.aurorahub.app.core.source.rule

import com.aurorahub.app.core.source.model.ContentSource
import com.aurorahub.app.core.source.model.ExploreGroup
import com.aurorahub.app.core.source.model.RuleSet
import com.aurorahub.app.core.source.model.SearchRules

/**
 * 自定义源规则校验（M3/R09）。
 *
 * 纯本地静态校验：不发起网络请求，只检查源元数据、各频道规则完整性与正则安全性，
 * 与 RuleEngine 的 ReDoS 防护阈值保持一致。UI 的「校验规则」按钮直接消费 [ValidationResult]。
 */
object SourceValidator {

    data class ValidationResult(
        val ok: Boolean,
        val issues: List<String>,
    ) {
        /** 供 UI 直接展示的一段式摘要。 */
        val summary: String
            get() = if (ok) "校验通过：规则结构完整" else "校验失败（${issues.size} 项）：${issues.joinToString("；")}"
    }

    /** 校验一个内容源，返回全部问题而不是遇到首个问题就停止。 */
    fun validate(source: ContentSource): ValidationResult {
        val issues = mutableListOf<String>()

        if (source.id.isBlank()) issues += "源 ID 不能为空"
        if (source.name.isBlank()) issues += "源名称不能为空"
        if (source.charset.isBlank()) issues += "charset 不能为空"
        val url = source.baseUrl.trim()
        if (url.isBlank()) {
            issues += "baseUrl 不能为空"
        } else if (!url.startsWith("http://") && !url.startsWith("https://") && !url.startsWith("data:")) {
            issues += "baseUrl 必须使用 http/https/data: 协议"
        }
        if (source.complianceNote.isBlank()) issues += "缺少合规/授权标注（complianceNote）"

        validateChannel(source.novel?.explores, source.novel?.search, "小说", issues)
        validateChannel(source.comic?.explores, source.comic?.search, "漫画", issues)
        validateChannel(source.video?.explores, source.video?.search, "视频", issues)
        validateChannel(source.live?.explores, source.live?.search, "直播", issues)

        if (source.novel == null && source.comic == null && source.video == null && source.live == null) {
            issues += "至少配置一个频道的规则"
        }
        return ValidationResult(issues.isEmpty(), issues)
    }

    private fun validateChannel(
        explores: List<ExploreGroup>?,
        search: SearchRules?,
        channel: String,
        issues: MutableList<String>,
    ) {
        explores?.forEachIndexed { index, group ->
            val label = "$channel 分组${index + 1}"
            if (group.name.isBlank()) issues += "$label：名称不能为空"
            if (group.url.isBlank()) issues += "$label：列表地址不能为空"
            validateRuleSet(group.rules, label, issues)
        }
        search?.let { rules ->
            if (rules.urlTemplate.isBlank()) issues += "$channel 搜索：URL 模板不能为空"
            validateRuleSet(rules.rules, "$channel 搜索", issues)
        }
    }

    private fun validateRuleSet(rules: RuleSet, label: String, issues: MutableList<String>) {
        if (rules.list.isBlank()) {
            issues += "$label：列表规则(list)不能为空"
        } else {
            checkRegexSafety(rules.list, "$label list", issues)
        }
        val optionalRules = listOf(
            "name" to rules.name,
            "author" to rules.author,
            "cover" to rules.cover,
            "intro" to rules.intro,
            "detailUrl" to rules.detailUrl,
            "extra1" to rules.extra1,
            "extra2" to rules.extra2,
            "playUrl" to rules.playUrl,
        )
        optionalRules.forEach { (field, rule) ->
            if (!rule.isNullOrBlank()) checkRegexSafety(rule, "$label $field", issues)
        }
    }

    /** 与 RuleEngine.compileSafeRegex 相同的三条启发式：长度、分组数、嵌套量词。 */
    private fun checkRegexSafety(rule: String, label: String, issues: MutableList<String>) {
        val first = rule.indexOf("##")
        if (first < 0) return
        val rest = rule.substring(first + 2)
        val pattern = if (rest.endsWith("##")) {
            val withoutTail = rest.removeSuffix("##")
            val separator = withoutTail.lastIndexOf("##")
            if (separator >= 0) withoutTail.substring(0, separator) else rest
        } else rest
        if (pattern.length > RuleEngine.MAX_REGEX_LENGTH) {
            issues += "$label：正则超过 ${RuleEngine.MAX_REGEX_LENGTH} 字符（潜在 ReDoS）"
            return
        }
        if (pattern.count { it == '(' } > RuleEngine.MAX_GROUP_COUNT) {
            issues += "$label：正则分组超过 ${RuleEngine.MAX_GROUP_COUNT} 个"
            return
        }
        if (hasNestedQuantifier(pattern)) issues += "$label：正则含嵌套量词（潜在 ReDoS）"
    }

    private fun hasNestedQuantifier(pattern: String): Boolean {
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
}
