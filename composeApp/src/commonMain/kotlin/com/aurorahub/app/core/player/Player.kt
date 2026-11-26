package com.aurorahub.app.core.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 播放器共享状态：平台实现绑定真实播放器并回报进度；
 * 平台不可用（如桌面无 libvlc）时切换 simulated，由 SimulatedPlayer 模拟推进。
 */
class PlayerState {
    val playing = MutableStateFlow(true)
    val positionMs = MutableStateFlow(0L)
    val durationMs = MutableStateFlow(0L)
    val simulated = MutableStateFlow(false)

    /** 平台实现注入的真实 seek */
    var seekHandler: ((Long) -> Unit)? = null

    fun toggle() {
        playing.value = !playing.value
    }

    fun seekTo(ms: Long) {
        positionMs.value = ms
        seekHandler?.invoke(ms)
    }

    fun update(pos: Long, dur: Long) {
        positionMs.value = pos
        if (dur > 0) durationMs.value = dur
    }
}

/** 平台播放器渲染 surface（真实播放器，失败时平台侧降级调用 SimulatedPlayer） */
@Composable
expect fun PlayerSurface(url: String, isLive: Boolean, poster: String, state: PlayerState, modifier: Modifier)

/** 模拟播放器：海报 + 播放按钮 + 进度推进（无编解码依赖，任何环境可用） */
@Composable
fun SimulatedPlayer(poster: String, isLive: Boolean, state: PlayerState, modifier: Modifier) {
    LaunchedEffect(poster) {
        state.simulated.value = true
        if (!isLive) state.update(0, 5 * 60 * 1000)
        while (true) {
            if (state.playing.value && !isLive) {
                val next = (state.positionMs.value + 500).coerceAtMost(state.durationMs.value)
                state.update(next, state.durationMs.value)
            }
            delay(500)
        }
    }
    val playing by state.playing.collectAsState()
    Box(modifier.background(Color(0xFF05070C))) {
        if (poster.isNotBlank()) {
            AsyncImage(
                model = poster,
                contentDescription = "视频封面",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier.clickable { state.toggle() }.background(Color.White.copy(alpha = 0.2f), CircleShape).padding(20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (playing) "暂停" else "播放", color = Color.White, fontWeight = FontWeight.Bold)
                }
                Text(if (isLive) "模拟直播信号" else "模拟播放器（本机无解码器）", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
            }
        }
    }
}
