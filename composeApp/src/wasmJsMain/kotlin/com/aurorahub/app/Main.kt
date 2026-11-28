package com.aurorahub.app

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import coil3.ImageLoader
import coil3.compose.setSingletonImageLoaderFactory
import coil3.network.ktor3.KtorNetworkFetcherFactory
import com.aurorahub.app.core.log.Log
import kotlinx.browser.document

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    // 浏览器端仅在本地开发域名输出全量日志，部署环境默认收敛到 WARNING 及以上
    val host = document.location?.hostname.orEmpty()
    Log.install(debug = host == "localhost" || host == "127.0.0.1")
    ComposeViewport(document.body!!) {
        // Web 端图片网络引擎：Coil + Ktor(fetch) 显式注册
        setSingletonImageLoaderFactory { context ->
            ImageLoader.Builder(context)
                .components { add(KtorNetworkFetcherFactory()) }
                .build()
        }
        App()
    }
}
