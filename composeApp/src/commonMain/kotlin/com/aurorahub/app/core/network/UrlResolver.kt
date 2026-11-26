package com.aurorahub.app.core.network

/**
 * 跨平台 URL 拼接：将相对地址解析为绝对地址。
 * 支持：绝对 http(s)/data:、协议相对 //host、根相对 /path、相对路径与 ../ 回溯。
 */
object UrlResolver {

    fun resolve(baseUrl: String, ref: String): String {
        if (ref.isBlank()) return baseUrl
        if (ref.startsWith("http://") || ref.startsWith("https://") || ref.startsWith("data:")) return ref
        if (ref.startsWith("//")) return baseUrl.substringBefore("://") + ":" + ref

        val schemeHost = baseUrl.schemeHost()
        val base = baseUrl.substringBefore("?")

        if (ref.startsWith("/")) return schemeHost + ref

        val pathStart = base.indexOf('/', schemeHost.length)
        val dirSegments = if (pathStart < 0) emptyList() else {
            base.substring(pathStart + 1).substringBeforeLast('/')
                .split('/').filter { it.isNotEmpty() && it != "." }
        }
        val out = ArrayDeque(dirSegments)
        for (seg in ref.split('/')) {
            when (seg) {
                "", "." -> {}
                ".." -> if (out.isNotEmpty()) out.removeLast()
                else -> out.addLast(seg)
            }
        }
        return schemeHost + "/" + out.joinToString("/")
    }

    private fun String.schemeHost(): String {
        val schemeEnd = indexOf("://")
        if (schemeEnd < 0) return this
        val pathStart = indexOf('/', schemeEnd + 3)
        return if (pathStart < 0) this else substring(0, pathStart)
    }
}
