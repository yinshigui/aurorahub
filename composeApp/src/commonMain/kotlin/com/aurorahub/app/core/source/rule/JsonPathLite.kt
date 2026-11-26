package com.aurorahub.app.core.source.rule

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * JSONPath-lite：支持 $.a.b.c、$.a[0]、$.a[*]、$.a[*].b 及无 $ 前缀形式。
 * 数组上的字段访问自动投影（flat-map）。
 */
object JsonPathLite {

    private sealed interface Token
    private data class Field(val name: String) : Token
    private data class Index(val n: Int) : Token
    private data object All : Token

    fun query(root: JsonElement, path: String): List<JsonElement> {
        val tokens = tokenize(path)
        if (tokens.isEmpty()) return listOf(root)
        var current = listOf(root)
        for (t in tokens) {
            if (current.isEmpty()) return emptyList()
            current = current.flatMap { step(it, t) }
        }
        return current
    }

    fun str(el: JsonElement?): String = when (el) {
        null -> ""
        is JsonPrimitive -> el.content
        else -> el.toString()
    }

    private fun step(el: JsonElement, t: Token): List<JsonElement> = when (t) {
        is Field -> when (el) {
            is JsonObject -> listOfNotNull(el[t.name])
            is JsonArray -> el.mapNotNull { (it as? JsonObject)?.get(t.name) }
            else -> emptyList()
        }
        is Index -> when (el) {
            is JsonArray -> if (t.n in el.indices) listOf(el[t.n]) else emptyList()
            else -> emptyList()
        }
        All -> when (el) {
            is JsonArray -> el.toList()
            is JsonObject -> el.values.toList()
            else -> emptyList()
        }
    }

    private fun tokenize(path: String): List<Token> {
        val p = if (path.startsWith("$")) path.substring(1) else path
        val tokens = mutableListOf<Token>()
        var i = 0
        while (i < p.length) {
            val c = p[i]
            when {
                c == '.' -> {
                    i++
                    val start = i
                    while (i < p.length && p[i] != '.' && p[i] != '[') i++
                    if (i > start) tokens += Field(p.substring(start, i))
                }
                c == '[' -> {
                    val end = p.indexOf(']', i)
                    if (end < 0) break
                    val inner = p.substring(i + 1, end).trim()
                    tokens += when {
                        inner == "*" -> All
                        inner == "'" || inner.isEmpty() -> All
                        else -> inner.toIntOrNull()?.let { Index(it) } ?: All
                    }
                    i = end + 1
                }
                else -> {
                    // 无前导点的裸字段（容错）
                    val start = i
                    while (i < p.length && p[i] != '.' && p[i] != '[') i++
                    if (i > start) tokens += Field(p.substring(start, i))
                }
            }
        }
        return tokens
    }
}
