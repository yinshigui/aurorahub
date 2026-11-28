package com.aurorahub.app.core.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.viewinterop.HtmlElementView
import coil3.compose.AsyncImage
import kotlinx.browser.document
import kotlinx.coroutines.delay
import org.w3c.dom.HTMLVideoElement

/**
 * Web 播放器：HtmlElementView 内嵌 HTML5 <video>（MP4/HLS 依赖浏览器原生能力）。
 * 受浏览器自动播放策略约束，初始静音播放。
 *
 * R10/D8：DOM 元素位于 Compose Canvas 之上，默认会拦截触控并吞掉 Compose 控制条点击。
 * 这里把 video 元素设为 pointer-events:none，触控事件穿透到 Compose 层的播放/暂停/进度控件；
 * 原生控件保持关闭（controls=false），交由 Compose 统一渲染，避免两套 UI 互相争抢手势。
 */
@OptIn(ExperimentalComposeUiApi::class, kotlin.js.ExperimentalWasmJsInterop::class)
@Composable
actual fun PlayerSurface(url: String, isLive: Boolean, poster: String, state: PlayerState, modifier: Modifier) {
    val playing by state.playing.collectAsState()
    var videoRef by remember { mutableStateOf<HTMLVideoElement?>(null) }

    Box(modifier.background(Color(0xFF05070C))) {
        // 海报垫底：video 无可渲染帧时透明露出
        if (poster.isNotBlank()) {
            AsyncImage(
                model = poster,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        HtmlElementView(
            factory = {
                (document.createElement("video") as HTMLVideoElement).apply {
                    controls = false
                    muted = true
                    autoplay = true
                    preload = "auto"
                    setAttribute("playsinline", "")
                    // 穿透触控到 Compose 控制条；video 只负责画面，不参与手势消费
                    setAttribute(
                        "style",
                        "width:100%;height:100%;background:transparent;" +
                            "pointer-events:none;touch-action:pan-y;",
                    )
                }
            },
            modifier = Modifier.fillMaxSize(),
            update = { video ->
                videoRef = video
                val wanted = if (url.startsWith("//")) "${windowProtocol()}$url" else url
                if (video.src != wanted) video.src = wanted
                if (playing) video.play() else video.pause()
            },
            onRelease = { video ->
                video.pause()
                video.src = ""
            },
        )

        LaunchedEffect(videoRef, url) {
            val video = videoRef ?: return@LaunchedEffect
            state.seekHandler = { ms -> video.currentTime = ms / 1000.0 }
            while (true) {
                val cur = video.currentTime
                val dur = video.duration
                if (dur.isFinite() && dur > 0) state.update((cur * 1000).toLong(), (dur * 1000).toLong())
                delay(500)
            }
        }
    }
}

private fun windowProtocol(): String = runCatching {
    kotlinx.browser.window.location.protocol
}.getOrDefault("https:")
