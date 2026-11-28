package com.aurorahub.app.core.network

import com.aurorahub.app.core.log.Log
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.readBytes
import io.ktor.http.HttpHeaders

/**
 * 轻量 HTTP 封装：统一 UA/Referer/超时，按源 charset 解码。
 * data: 前缀的"伪地址"直接返回其内嵌 JSON，用于零网络依赖的演示源。
 */
class Http {

    val client = HttpClient {
        expectSuccess = false
        install(HttpTimeout) {
            requestTimeoutMillis = 20_000
            connectTimeoutMillis = 15_000
        }
    }

    suspend fun getBytes(url: String, referer: String? = null, timeoutMs: Long = 20_000): ByteArray {
        if (url.startsWith(DATA_PREFIX)) return url.removePrefix(DATA_PREFIX).encodeToByteArray()
        // 记录网络异常后继续抛出，由仓储层既有 runCatching 兜底，保持原行为不变
        return try {
            val response: HttpResponse = client.get(url) {
                header(HttpHeaders.UserAgent, UA)
                header(HttpHeaders.Accept, "*/*")
                header(HttpHeaders.AcceptLanguage, "zh-CN,zh;q=0.9")
                referer?.let { header("Referer", it) }
            }
            response.readBytes()
        } catch (e: Exception) {
            Log.e("HTTP 抓取失败 url=$url referer=$referer timeoutMs=$timeoutMs", e)
            throw e
        }
    }

    suspend fun getText(url: String, charset: String = "UTF-8", referer: String? = null): String {
        val bytes = getBytes(url, referer)
        return decodeBytes(bytes, charset)
    }

    companion object {
        const val UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36 AuroraHub/1.0"
        const val DATA_PREFIX = "data:application/json,"
    }
}
