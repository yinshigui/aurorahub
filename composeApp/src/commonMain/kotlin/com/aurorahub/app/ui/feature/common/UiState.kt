package com.aurorahub.app.ui.feature.common

import com.aurorahub.app.core.data.DataFailure
import com.aurorahub.app.core.data.ResultState
import com.aurorahub.app.core.data.userMessage

/**
 * Presentation 层统一 UI 状态（M3/R07）。
 *
 * 保留 M2/R06 的四类语义：Loading / Success / Fallback / Error，
 * 其中 Fallback 仍携带演示数据，UI 继续用 ErrorBox(compact + demoData) 展示角标；
 * Error 覆盖 NetworkError / ParseError / Error 三种无数据失败，UI 用全屏 ErrorBox + 重试。
 */
sealed interface UiState<out T> {

    /** 首次加载中。 */
    data object Loading : UiState<Nothing>

    /** 成功或兜底数据。[isFallback] 为 true 时必须显示「演示数据」标识。 */
    data class Success<T>(
        val data: T,
        val isFallback: Boolean = false,
        val message: String = "",
    ) : UiState<T>

    /** 失败且没有可用数据。 */
    data class Error(val message: String, val failure: DataFailure? = null) : UiState<Nothing>

    /** 成功但结果为空。 */
    data class Empty(val message: String = "暂无内容") : UiState<Nothing>
}

/** 读取成功/兜底态的数据；加载、失败、空态返回 null。 */
fun <T> UiState<T>.dataOrNull(): T? = (this as? UiState.Success)?.data

/** 是否正在使用兜底/演示数据。 */
val UiState<*>.usingFallback: Boolean
    get() = this is UiState.Success && this.isFallback

/** 把仓储层 [ResultState] 映射为 UI 状态，错误文案沿用 M2 的 userMessage()。 */
fun <T> ResultState<T>.toUiState(): UiState<T> = when (this) {
    is ResultState.Success -> if (data is List<*> && data.isEmpty()) UiState.Empty() else UiState.Success(data)
    is ResultState.Fallback -> UiState.Success(data, isFallback = true, message = userMessage())
    is ResultState.NetworkError -> UiState.Error(userMessage(), failure)
    is ResultState.ParseError -> UiState.Error(userMessage(), failure)
    is ResultState.Error -> UiState.Error(userMessage(), failure)
    is ResultState.Empty -> UiState.Empty(reason)
}

/**
 * 把一个带数据的 [ResultState] 转成另一种数据类型的失败态。
 * 用于「详情 + 目录」「详情 + 相关推荐」等组合 UI：其中一项失败时保留错误语义。
 */
fun <T> ResultState<*>.failureUiState(): UiState<T> = when (this) {
    is ResultState.NetworkError -> UiState.Error(userMessage(), failure)
    is ResultState.ParseError -> UiState.Error(userMessage(), failure)
    is ResultState.Error -> UiState.Error(userMessage(), failure)
    is ResultState.Empty -> UiState.Empty(reason)
    else -> UiState.Error("加载失败")
}

/** 把任意 [UiState] 的失败信息提取为可展示文案。 */
fun UiState<*>.errorMessage(): String = when (this) {
    is UiState.Error -> message
    is UiState.Empty -> message
    else -> ""
}
