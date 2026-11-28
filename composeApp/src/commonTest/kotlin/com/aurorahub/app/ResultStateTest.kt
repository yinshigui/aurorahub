package com.aurorahub.app

import com.aurorahub.app.core.data.DataFailure
import com.aurorahub.app.core.data.ResultState
import com.aurorahub.app.core.data.asResultState
import com.aurorahub.app.core.data.userMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * R06 错误分类回归测试。
 *
 * 历史 Bug：NETWORK_HINTS 含宽泛子串 "io"，而所有 `*Exception` 类名都包含 "io"，
 * 导致任何异常都被判为 NETWORK、ParseError 永不可达。这里用 QA 复现用例做回归。
 *
 * 网络异常用同名测试替身（分类基于 ::class.simpleName，可跨 JVM/Wasm 稳定验证，
 * 无需在 commonTest 构造需要真实响应对象的 Ktor 异常）。
 */
private class IOException(message: String) : Exception(message)
private class SocketException(message: String) : Exception(message)
private class SocketTimeoutException(message: String) : Exception(message)
private class ConnectException(message: String) : Exception(message)
private class UnknownHostException(message: String) : Exception(message)
private class HttpRequestException(message: String) : Exception(message)
private class ClientRequestException(message: String) : Exception(message)
private class ServerResponseException(message: String) : Exception(message)

/** 序列化异常替身；分类基于 simpleName，覆盖 JsonSerializationException 这一名称。 */
private class JsonSerializationException(message: String) : Exception(message)

class ResultStateTest {

    private fun assertKind(expected: DataFailure.Kind, error: Throwable, context: String = "详情解析失败") {
        val failure = DataFailure.from(error, context)
        assertEquals(
            expected,
            failure.kind,
            "${error::class.simpleName} 应归类为 $expected，实际 ${failure.kind}",
        )
    }

    private inline fun <reified S : ResultState<*>> assertState(error: Throwable, context: String = "详情解析失败") {
        val state = DataFailure.from(error, context).asResultState()
        assertTrue(state is S, "${error::class.simpleName} 应映射为 ${S::class.simpleName}，实际 $state")
    }

    @Test
    fun `精确网络异常类名归类为NETWORK`() {
        val errors = listOf(
            IOException("连接失败"),
            SocketException("socket closed"),
            SocketTimeoutException("read timed out"),
            ConnectException("connection refused"),
            UnknownHostException("no such host"),
            HttpRequestException("bad request"),
            ClientRequestException("404"),
            ServerResponseException("500"),
        )
        errors.forEach { error ->
            assertKind(DataFailure.Kind.NETWORK, error, "频道列表抓取失败")
            assertState<ResultState.NetworkError>(error, "频道列表抓取失败")
            assertTrue(DataFailure.from(error, "抓取").asResultState().userMessage().contains("网络请求失败"))
        }
    }

    @Test
    fun `解析异常类名或消息归类为PARSE`() {
        val errors = listOf(
            JsonSerializationException("bad json"),
            NumberFormatException("bad number"),
            IndexOutOfBoundsException("index 9 out of bounds"),
            NullPointerException("null value"),
            IllegalArgumentException("bad regex pattern"),
        )
        errors.forEach { error ->
            assertKind(DataFailure.Kind.PARSE, error)
            assertState<ResultState.ParseError>(error)
        }

        // message 含 request 但明确是解析错误时，不得被误判为网络失败
        val parseWithRequestWord = IllegalArgumentException("request body parse failed")
        assertKind(DataFailure.Kind.PARSE, parseWithRequestWord, "频道列表抓取失败")
        assertState<ResultState.ParseError>(parseWithRequestWord, "频道列表抓取失败")
    }

    @Test
    fun `解析上下文中的非法参数异常归类为PARSE`() {
        val error = IllegalArgumentException("正则规则非法")
        assertKind(DataFailure.Kind.PARSE, error, "详情解析失败")
        assertState<ResultState.ParseError>(error, "详情解析失败")
    }

    @Test
    fun `回归IllegalStateException不得判为NETWORK`() {
        // "Exception" 包含子串 "io"；旧实现会把这里判成 NETWORK
        val error = IllegalStateException("模拟解析异常")
        assertKind(DataFailure.Kind.UNKNOWN, error)
        assertTrue(DataFailure.from(error, "详情解析失败").kind != DataFailure.Kind.NETWORK)
        assertState<ResultState.Error>(error)

        val unsupported = UnsupportedOperationException("not supported")
        assertKind(DataFailure.Kind.UNKNOWN, unsupported)
        assertState<ResultState.Error>(unsupported)
    }

    @Test
    fun `兜底态文案随错误分类变化`() {
        val networkFallback = ResultState.Fallback(
            listOf("演示"),
            DataFailure.from(IOException("超时"), "频道列表抓取失败"),
        )
        val parseFallback = ResultState.Fallback(
            listOf("演示"),
            DataFailure.from(JsonSerializationException("bad json"), "详情解析失败"),
        )
        val unknownFallback = ResultState.Fallback(
            listOf("演示"),
            DataFailure.from(IllegalStateException("未知"), "详情解析失败"),
        )

        assertTrue(networkFallback.userMessage().contains("内容源不可用"))
        assertTrue(parseFallback.userMessage().contains("解析失败"))
        assertTrue(unknownFallback.userMessage().contains("加载失败"))
    }
}
