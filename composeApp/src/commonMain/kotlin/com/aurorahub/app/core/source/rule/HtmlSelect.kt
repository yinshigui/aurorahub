package com.aurorahub.app.core.source.rule

import com.aurorahub.app.core.network.UrlResolver
import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Document
import com.fleeksoft.ksoup.nodes.Element

/**
 * HTML 链式选择器（legado 简化版）：
 *  - css:xxx           CSS 选择器，选中**所有**匹配
 *  - class.x / id.x / tag.x   链式取**第一个**匹配；以 * 结尾选中全部（class.x*）
 *  - children          全部子元素
 *  - 最终操作：text / ownText / html / textNodes / 其余按属性名（href、src、title…）
 */
object HtmlSelect {

    fun parse(html: String): Document = Ksoup.parse(html)

    /** 执行链式选择，返回匹配元素（不含最终操作） */
    fun select(root: Element, chain: List<String>): List<Element> {
        var current: List<Element> = listOf(root)
        for (step in chain) {
            if (isFinalOp(step)) return current
            current = current.flatMap { el -> selectOne(el, step) }
            if (current.isEmpty()) return emptyList()
        }
        return current
    }

    /** 对单元素执行最终操作求值 */
    fun evaluate(el: Element, op: String, baseUrl: String): String = when (op) {
        "text" -> el.text()
        "ownText" -> el.ownText()
        "html", "innerHtml" -> el.html()
        "textNodes" -> el.textNodes().joinToString("\n") { it.text() }
        "href", "src" -> el.absUrl(op).ifBlank { UrlResolver.resolve(baseUrl, el.attr(op)) }
        else -> el.attr(op.removePrefix("attr."))
    }

    fun isFinalOp(step: String): Boolean = when (step) {
        "text", "ownText", "html", "innerHtml", "textNodes" -> true
        else -> false
    }

    private fun selectOne(el: Element, step: String): List<Element> {
        val all = step.endsWith("*")
        val s = step.removeSuffix("*")
        val matched: List<Element> = when {
            s.startsWith("css:") -> el.select(s.removePrefix("css:")).toList()
            s.startsWith("class.") -> el.getElementsByClass(s.removePrefix("class.")).toList()
            s.startsWith("id.") -> listOfNotNull(el.getElementById(s.removePrefix("id.")))
            s.startsWith("tag.") -> el.getElementsByTag(s.removePrefix("tag.")).toList()
            s == "children" -> el.children().toList()
            else -> el.select(s).toList()
        }
        // css: 始终全选；链式步骤默认取第一个，加 * 选中全部
        return when {
            s.startsWith("css:") -> matched
            all -> matched
            else -> matched.take(1)
        }
    }
}
