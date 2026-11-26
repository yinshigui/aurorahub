package com.aurorahub.app.core.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import kotlinx.coroutines.delay
import uk.co.caprica.vlcj.player.component.EmbeddedMediaPlayerComponent

@Composable
actual fun PlayerSurface(url: String, isLive: Boolean, poster: String, state: PlayerState, modifier: Modifier) {
    val component = remember(url) {
        runCatching {
            EmbeddedMediaPlayerComponent().apply {
                mediaPlayer().media().play(url)
                mediaPlayer().controls().setRepeat(true)
            }
        }.getOrElse { null }
    }

    if (component == null) {
        SimulatedPlayer(poster, isLive, state, modifier)
        return
    }

    DisposableEffect(component) {
        onDispose { runCatching { component.release() } }
    }

    LaunchedEffect(component) {
        while (true) {
            val mp = component.mediaPlayer()
            state.update(mp.status().time(), mp.status().length())
            delay(500)
        }
    }
    LaunchedEffect(state.playing.value) {
        runCatching { component.mediaPlayer().controls().setPause(!state.playing.value) }
    }
    state.seekHandler = { ms -> runCatching { component.mediaPlayer().controls().setTime(ms) } }

    SwingPanel(
        factory = { component },
        modifier = modifier,
    )
}
