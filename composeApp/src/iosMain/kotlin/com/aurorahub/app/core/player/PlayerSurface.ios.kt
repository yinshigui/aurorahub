package com.aurorahub.app.core.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import com.aurorahub.app.core.log.Log
import kotlinx.coroutines.delay
import platform.AVFoundation.AVLayerVideoGravityResizeAspectFill
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVPlayerItem
import platform.AVFoundation.AVPlayerLayer
import platform.AVFoundation.CMTimeGetSeconds
import platform.AVFoundation.CMTimeMakeWithSeconds
import platform.Foundation.NSURL
import platform.UIKit.UIView

@Composable
actual fun PlayerSurface(url: String, isLive: Boolean, poster: String, state: PlayerState, modifier: Modifier) {
    // R10/D9：NSURL.URLWithString 对空串/非法地址返回 null，原实现 `!!` 会直接崩溃。
    // 现在保留可空播放器：非法地址只记日志并渲染空 layer，海报与控制条仍由 Compose 提供。
    // 用可空引用而不是构造 AVPlayer()，避免依赖未在本机验证过的 Objective-C init 映射。
    val player: AVPlayer? = remember(url) {
        val nsUrl = NSURL.URLWithString(url)
        if (nsUrl == null) {
            Log.w("iOS 播放器收到非法或空播放地址，已降级为空播放器：url=$url")
            null
        } else {
            AVPlayer.playerWithPlayerItem(AVPlayerItem.playerWithURL(nsUrl))
        }
    }

    DisposableEffect(player) { onDispose { player?.pause() } }

    LaunchedEffect(player) {
        val active = player ?: return@LaunchedEffect
        active.play()
        while (true) {
            val pos = CMTimeGetSeconds(active.currentTime())
            val dur = active.currentItem?.let { CMTimeGetSeconds(it.duration) } ?: 0.0
            if (!pos.isNaN()) state.update((pos * 1000).toLong(), (dur * 1000).toLong())
            delay(500)
        }
    }
    LaunchedEffect(state.playing.value) {
        if (state.playing.value) player?.play() else player?.pause()
    }
    state.seekHandler = { ms ->
        if (player != null) player.seekTo(CMTimeMakeWithSeconds(ms / 1000.0, 600))
    }

    UIKitView(
        factory = {
            val view = UIView()
            val layer = AVPlayerLayer()
            layer.player = player
            layer.videoGravity = AVLayerVideoGravityResizeAspectFill
            view.layer.addSublayer(layer)
            view
        },
        update = { view ->
            view.layer.sublayers?.firstOrNull()?.setFrame(view.bounds)
        },
        modifier = modifier,
    )
}
