package com.aurorahub.app.core.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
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
    val player = remember(url) {
        val item = AVPlayerItem.playerWithURL(NSURL.URLWithString(url)!!)
        AVPlayer.playerWithPlayerItem(item)
    }

    DisposableEffect(player) { onDispose { player.pause() } }

    LaunchedEffect(player) {
        player.play()
        while (true) {
            val pos = CMTimeGetSeconds(player.currentTime())
            val dur = player.currentItem?.let { CMTimeGetSeconds(it.duration) } ?: 0.0
            if (!pos.isNaN()) state.update((pos * 1000).toLong(), (dur * 1000).toLong())
            delay(500)
        }
    }
    LaunchedEffect(state.playing.value) {
        if (state.playing.value) player.play() else player.pause()
    }
    state.seekHandler = { ms -> player.seekTo(CMTimeMakeWithSeconds(ms / 1000.0, 600)) }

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
