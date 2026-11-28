package com.aurorahub.app.core.perf

import com.aurorahub.app.core.log.Log
import kotlin.time.Clock

/**
 * 轻量启动打点（M4/R13）。使用 commonMain 可用的 [Clock]，四端行为一致。
 *
 * 用法：App() 组合开始时调用 [markAppStart]，首帧 LaunchedEffect 中调用 [markFirstFrame]。
 * 日志以 `启动耗时` 为前缀，Release 构建由 Log 收敛为 WARNING 以上，不输出 INFO。
 */
object StartupTimer {

    private var startMillis: Long = 0L

    /** 记录 App 组合开始时间；重复调用以最后一次为准。 */
    fun markAppStart() {
        startMillis = nowMillis()
    }

    /**
     * 输出从 [markAppStart] 到首帧的耗时。未调用 [markAppStart] 时返回 null。
     * 返回值供测试/文档采样，避免只靠肉眼看日志。
     */
    fun markFirstFrame(label: String = "首帧"): Long? {
        if (startMillis == 0L) return null
        val elapsed = nowMillis() - startMillis
        Log.i("启动耗时 $label=${elapsed}ms")
        return elapsed
    }

    private fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()
}
