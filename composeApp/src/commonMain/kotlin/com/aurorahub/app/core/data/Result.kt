package com.aurorahub.app.core.data

/**
 * 统一结果模型（R06）。
 *
 * 设计目标：把「成功」「网络失败」「解析失败」「兜底数据」四类语义显式化，
 * 同时不破坏 UI 层对原有 `List<T>` / `T` 返回方法的大量调用点——
 * 仓储保留旧方法（内部取 [ResultState.valueOr]），并新增 `xxxResult()` 双轨 API 供 UI 消费。
 */
sealed class ResultState<out T> {

    /** 源规则真实返回的数据。 */
    data class Success<out T>(val data: T) : ResultState<T>()

    /** 抓取/解析失败后使用 BuiltinData 演示数据；[data] 可直接渲染，但 UI 必须标注「演示数据」。 */
    data class Fallback<out T>(val data: T, val failure: DataFailure) : ResultState<T>()

    /** 纯网络失败，没有可用的演示数据。 */
    data class NetworkError(val failure: DataFailure) : ResultState<Nothing>()

    /** 数据解析失败，没有可用的演示数据。 */
    data class ParseError(val failure: DataFailure) : ResultState<Nothing>()

    /** 其他失败（源配置缺失等）。 */
    data class Error(val failure: DataFailure) : ResultState<Nothing>()

    /** 成功但结果为空（区别于失败）。 */
    data class Empty(val reason: String = "暂无内容") : ResultState<Nothing>()

    /** 成功或兜底时的数据；失败态返回 null。 */
    fun dataOrNull(): T? = when (this) {
        is Success -> data
        is Fallback -> data
        else -> null
    }

    /** 是否正在使用演示/兜底数据，UI 据此展示角标。 */
    val isFallback: Boolean
        get() = this is Fallback
}

/** 取结果数据，失败态使用调用方提供的默认值（仓储传 BuiltinData）。 */
fun <T> ResultState<T>.valueOr(default: T): T = dataOrNull() ?: default

/** 按错误类型映射到对应的失败状态；UNKNOWN 归为 [ResultState.Error]。 */
fun DataFailure.asResultState(): ResultState<Nothing> = when (kind) {
    DataFailure.Kind.NETWORK -> ResultState.NetworkError(this)
    DataFailure.Kind.PARSE -> ResultState.ParseError(this)
    DataFailure.Kind.UNKNOWN -> ResultState.Error(this)
}

/** 供 UI 直接展示的中文文案。 */
fun ResultState<*>.userMessage(): String = when (this) {
    is ResultState.Success -> ""
    is ResultState.Fallback -> when (failure.kind) {
        DataFailure.Kind.NETWORK -> "内容源不可用，已展示演示数据"
        DataFailure.Kind.PARSE -> "解析失败，已展示演示数据"
        DataFailure.Kind.UNKNOWN -> "加载失败，已展示演示数据"
    }
    is ResultState.NetworkError -> "网络请求失败：${failure.message}"
    is ResultState.ParseError -> "数据解析失败：${failure.message}"
    is ResultState.Error -> failure.message
    is ResultState.Empty -> reason
}

/**
 * 失败详情。[cause] 只用于日志/排障，不参与 UI 渲染。
 *
 * 分类策略（R06 修正）：
 * 1. 网络失败：按「精确类名 / 精确后缀」匹配 IOException、SocketException、
 *    TimeoutException、ConnectException、UnknownHostException、ClientRequestException 等。
 *    绝不使用宽泛子串（例如 "io" 会命中所有 `*Exception`，导致解析异常被误判为网络失败）。
 * 2. 解析失败：类名或 message 命中 json/serial/parse/regex/format/index/null 等提示；
 *    解析上下文中的 IllegalArgumentException 也归为解析失败。
 * 3. 其他一律 UNKNOWN，不默认当作网络失败。
 *
 * commonMain 不能稳定引用 Ktor 的具体异常类型，因此使用类名匹配；
 * Ktor 的 ClientRequestException / ServerResponseException 已列入精确名单。
 */
data class DataFailure(
    val kind: Kind,
    val message: String,
    val cause: Throwable? = null,
) {

    enum class Kind { NETWORK, PARSE, UNKNOWN }

    companion object {

        /** 精确网络异常类名；不使用子串匹配，避免 "io" 命中 Exception。 */
        private val NETWORK_EXACT_NAMES = setOf(
            "IOException",
            "SocketException",
            "SocketTimeoutException",
            "TimeoutException",
            "ConnectException",
            "ConnectionException",
            "UnknownHostException",
            "HttpRequestException",
            "ClientRequestException",
            "ServerResponseException",
            "HttpResponseException",
            "RequestTimeoutException",
            "ReceiveTimeoutException",
        )

        /** 精确后缀，覆盖自定义网络异常子类（如 FileIOException、ReadTimeoutException）。 */
        private val NETWORK_SUFFIXES = listOf(
            "IOException",
            "SocketException",
            "TimeoutException",
            "ConnectException",
            "UnknownHostException",
        )

        /** 解析提示：类名或 message 命中即可判定为解析失败。 */
        private val PARSE_HINTS = listOf(
            "parse", "serial", "json", "regex", "format", "index", "null", "cast", "decode",
        )

        /** 解析上下文标识：仅用于把 IllegalArgumentException 归入解析失败。 */
        private val PARSE_CONTEXT_HINTS = listOf("解析", "parse", "decode")

        private fun isNetworkException(name: String): Boolean =
            name in NETWORK_EXACT_NAMES || NETWORK_SUFFIXES.any { name.endsWith(it, ignoreCase = true) }

        /** 从抛出的异常构建失败详情，并保留原始异常供日志使用。 */
        fun from(error: Throwable, context: String): DataFailure {
            val name = error::class.simpleName.orEmpty()
            val detail = error.message?.takeIf { it.isNotBlank() } ?: name
            val searchable = "$name $detail"
            val kind = when {
                isNetworkException(name) -> Kind.NETWORK
                PARSE_HINTS.any { searchable.contains(it, ignoreCase = true) } -> Kind.PARSE
                // 解析上下文中的通用参数异常（含正则编译失败）归为解析失败；
                // IllegalStateException 等无关异常仍保留 UNKNOWN。
                name == "IllegalArgumentException" &&
                    PARSE_CONTEXT_HINTS.any { context.contains(it, ignoreCase = true) } -> Kind.PARSE
                else -> Kind.UNKNOWN
            }
            return DataFailure(kind, "$context：$detail", error)
        }

        /** 源ID不存在：属于配置问题，不是网络失败。 */
        fun missingSource(channel: String, sourceId: String): DataFailure =
            DataFailure(Kind.UNKNOWN, "$channel 内容源不存在：$sourceId")

        /** 频道规则缺失：属于配置问题。 */
        fun missingRule(channel: String, sourceId: String): DataFailure =
            DataFailure(Kind.UNKNOWN, "$channel 内容源缺少可用规则：$sourceId")

        /** 解析成功但结果为空。 */
        fun empty(channel: String, context: String, error: Throwable? = null): DataFailure =
            if (error != null) from(error, context)
            else DataFailure(Kind.UNKNOWN, "$channel $context 返回空结果")
    }
}
