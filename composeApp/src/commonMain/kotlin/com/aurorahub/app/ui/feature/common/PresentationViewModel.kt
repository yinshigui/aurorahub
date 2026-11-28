package com.aurorahub.app.ui.feature.common

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/** 默认协程作用域：生产由 Koin 调用，测试可注入 TestScope。 */
fun defaultPresentationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

/**
 * ViewModel 公共基类（M3/R07）。
 *
 * 说明：使用注入的 [CoroutineScope] 而不是 viewModelScope，原因有二：
 * 1. commonTest 在没有 Main dispatcher 的环境下也能直接实例化并驱动协程；
 * 2. KMP 四端行为一致，避免桌面/Wasm 端 Main dispatcher 实现差异。
 * Compose 侧仍由 koinViewModel() 持有 ViewModel 实例，配置变更时状态保持。
 */
abstract class PresentationViewModel(
    parentScope: CoroutineScope? = null,
) : ViewModel() {

    /**
     * 始终创建子作用域：KLight 测试注入 TestScope 时可被 runTest 驱动，
     * 而 onCleared() 只取消这个子作用域，不会误伤测试框架自己的 TestScope。
     */
    protected val scope: CoroutineScope = CoroutineScope(
        (parentScope ?: defaultPresentationScope()).coroutineContext + SupervisorJob(),
    )

    /** 供单测/预览显式释放协程；生产由 Compose 生命周期调用 [onCleared]。 */
    fun dispose() = onCleared()

    /** ViewModel 退出组合后释放协程，避免泄漏。 */
    override fun onCleared() {
        scope.cancel()
        super.onCleared()
    }
}
