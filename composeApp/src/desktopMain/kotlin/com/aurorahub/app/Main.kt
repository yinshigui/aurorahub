package com.aurorahub.app

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.aurorahub.app.core.log.Log

fun main() {
    // 显式 JVM 参数 -Daurorahub.debug=true 才开启全量日志，默认 Release 级别收敛
    Log.install(debug = System.getProperty("aurorahub.debug") == "true")
    // 沙箱/受限网络环境：由环境变量注入 JVM 代理（OkHttp 默认 ProxySelector 会读取这些属性）
    proxyFromEnv()
    application {
        Window(
            onCloseRequest = ::exitApplication,
            title = "极光盒 AuroraHub",
            state = rememberWindowState(width = 1280.dp, height = 800.dp),
        ) {
            Surface(Modifier.fillMaxSize()) {
                App()
            }
        }
    }
}

private fun proxyFromEnv() {
    val raw = System.getenv("HTTPS_PROXY") ?: System.getenv("https_proxy")
        ?: System.getenv("HTTP_PROXY") ?: System.getenv("http_proxy") ?: return
    runCatching {
        val uri = java.net.URI(if (raw.contains("://")) raw else "http://$raw")
        val host = uri.host ?: return
        val port = if (uri.port > 0) uri.port else 80
        listOf("http", "https").forEach { scheme ->
            System.setProperty("$scheme.proxyHost", host)
            System.setProperty("$scheme.proxyPort", port.toString())
        }
    }
}
