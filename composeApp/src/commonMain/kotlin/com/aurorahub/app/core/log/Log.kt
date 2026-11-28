package com.aurorahub.app.core.log

import io.github.aakira.napier.Antilog
import io.github.aakira.napier.DebugAntilog
import io.github.aakira.napier.LogLevel
import io.github.aakira.napier.Napier

/**
 * 统一日志门面：业务代码只依赖本对象，不直接依赖日志库实现。
 *
 * 四端入口调用 [install] 一次：
 * - debug = true：DebugAntilog 输出全部级别（Android logcat / JVM / Darwin / 浏览器 console）。
 * - debug = false：只输出 WARNING 及以上，且不打印堆栈明细，避免 Release 泄漏敏感信息。
 *
 * 未初始化时 Napier 无 antilog，所有日志调用自动降级为空操作，不影响业务。
 */
object Log {

    const val TAG: String = "AuroraHub"

    /** 在平台入口调用且只调用一次；重复调用会叠加 antilog，故内部先清空。 */
    fun install(debug: Boolean) {
        Napier.takeLogarithm()
        Napier.base(if (debug) DebugAntilog(TAG) else ReleaseAntilog)
    }

    fun d(message: String, tag: String = TAG) {
        Napier.d(message = message, tag = tag)
    }

    fun i(message: String, tag: String = TAG) {
        Napier.i(message = message, tag = tag)
    }

    fun w(message: String, throwable: Throwable? = null, tag: String = TAG) {
        Napier.w(message = message, throwable = throwable, tag = tag)
    }

    fun e(message: String, throwable: Throwable? = null, tag: String = TAG) {
        Napier.e(message = message, throwable = throwable, tag = tag)
    }
}

/** Release 收敛：仅 WARNING/ERROR/ASSERT，输出精简上下文而非完整堆栈。 */
private object ReleaseAntilog : Antilog() {

    override fun isEnable(priority: LogLevel, tag: String?): Boolean =
        priority.ordinal >= LogLevel.WARNING.ordinal

    override fun performLog(
        priority: LogLevel,
        tag: String?,
        throwable: Throwable?,
        message: String?,
    ) {
        val cause = throwable?.let { " | ${it::class.simpleName}: ${it.message}" }.orEmpty()
        println("[${tag ?: Log.TAG}][${priority.name}]${message.orEmpty()}$cause")
    }
}
