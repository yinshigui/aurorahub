package com.aurorahub.app.platform

/**
 * Android 平台运行时入口。MainActivity 在 setContent 前写入应用私有目录路径，
 * 供 commonMain 的 LocalStore 等通过 expect/actual 使用。
 */
object AndroidPlatform {
    lateinit var filesDir: String
}
