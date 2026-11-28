package com.aurorahub.app.platform

import android.content.Context

/**
 * Android 平台运行时入口（R10/D13）。
 *
 * 改动前：公开可变 `lateinit var filesDir` 由 MainActivity 直接赋值，任何调用方都能改写，
 * 且未初始化时抛的是无上下文的 UninitializedPropertyAccessException。
 *
 * 改动后：只暴露显式初始化入口 [init] 与只读派生属性 [filesDir]；Context 以
 * `applicationContext` 形式持有，避免持有 Activity 造成泄漏。未初始化时 [requireAppDataDir]
 * 抛出带中文指引的 IllegalStateException，便于多入口/测试场景快速定位。
 */
object AndroidPlatform {

    @Volatile
    private var appContext: Context? = null

    /** 在 MainActivity.onCreate（及任何其他入口的 setContent）之前调用，可重复调用。 */
    fun init(context: Context) {
        appContext = context.applicationContext
    }

    /** 兼容原有读取方：只读派生属性，语义与原 filesDir 完全一致。 */
    val filesDir: String
        get() = requireAppDataDir()

    /** appDataDir() 的显式取数入口：不依赖外部可写状态。 */
    fun requireAppDataDir(): String {
        val context = appContext ?: error(
            "AndroidPlatform 尚未初始化：请在 MainActivity.onCreate 中调用 AndroidPlatform.init(applicationContext)",
        )
        return context.filesDir.absolutePath
    }
}
