package com.aurorahub.app.ui.feature.video

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aurorahub.app.core.data.VideosRepository
import com.aurorahub.app.core.data.model.MediaHistoryItem
import com.aurorahub.app.core.data.model.VideoInfo
import com.aurorahub.app.core.player.PlayerState
import com.aurorahub.app.core.player.PlayerSurface
import com.aurorahub.app.core.store.LocalStore
import com.aurorahub.app.ui.components.CoverImage
import com.aurorahub.app.ui.components.LoadingBox
import com.aurorahub.app.ui.components.SectionTitle
import com.aurorahub.app.ui.navigation.Routes
import kotlin.time.Clock
import org.koin.compose.getKoin

// ============================ 视频列表 ============================

@Composable
fun VideoListScreen(onNavigate: (String) -> Unit) {
    val koin = getKoin()
    val repo = remember { koin.get<VideosRepository>() }
    val sources = remember { koin.get<com.aurorahub.app.core.source.SourceManager>() }

    val allSources = remember { sources.enabledSources().filter { it.video != null } }
    var sourceIndex by remember { mutableStateOf(0) }
    var videos by remember { mutableStateOf<List<VideoInfo>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    val source = allSources.getOrNull(sourceIndex)
    val groups = remember(source) { source?.video?.explores?.map { it.name } ?: emptyList() }

    LaunchedEffect(sourceIndex) {
        val s = source ?: run { loading = false; return@LaunchedEffect }
        loading = true
        videos = repo.explore(s.id, 0)
        loading = false
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("视频影库", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        if (allSources.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                allSources.forEachIndexed { i, s ->
                    Text(
                        s.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (i == sourceIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(20.dp))
                            .clickable { sourceIndex = i }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            groups.forEachIndexed { i, g ->
                Text(
                    g,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (i == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(20.dp))
                        .clickable { }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        if (loading) {
            LoadingBox()
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(220.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                itemsIndexed(videos) { _, v -> VideoCard(v) { onNavigate(Routes.videoDetail(v.sourceId, v.id)) } }
            }
        }
    }
}

@Composable
private fun VideoCard(v: VideoInfo, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
            CoverImage(v.cover, v.name, Modifier.fillMaxSize())
            Text(
                v.duration.ifBlank { "" },
                Modifier.align(Alignment.BottomEnd).padding(6.dp).background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
                color = Color.White, style = MaterialTheme.typography.labelSmall,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(v.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("${v.views.ifBlank { "—" }} 播放", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ============================ 播放页 ============================

@Composable
fun VideoDetailScreen(sourceId: String, videoId: String, onBack: () -> Unit, onNavigate: (String) -> Unit) {
    val koin = getKoin()
    val repo = remember { koin.get<VideosRepository>() }
    val store = remember { koin.get<LocalStore>() }

    var video by remember { mutableStateOf<VideoInfo?>(null) }
    var related by remember { mutableStateOf<List<VideoInfo>>(emptyList()) }
    val playerState = remember { PlayerState() }

    LaunchedEffect(sourceId, videoId) {
        val v = repo.detail(sourceId, videoId)
        video = v
        related = repo.explore(sourceId, 0).filterNot { it.id == v.id }
        store.addHistory(
            MediaHistoryItem(
                MediaHistoryItem.Kind.VIDEO, sourceId, v.id, v.name, v.cover,
                Routes.videoDetail(sourceId, v.id),
                Clock.System.now().toEpochMilliseconds(),
            )
        )
    }

    val v = video
    if (v == null) { LoadingBox("解析片源…"); return }

    val playing by playerState.playing.collectAsState()
    val position by playerState.positionMs.collectAsState()
    val duration by playerState.durationMs.collectAsState()

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            PlayerSurface(
                url = v.playUrl.ifBlank { videoId },
                isLive = false,
                poster = v.cover,
                state = playerState,
                modifier = Modifier.fillMaxWidth().height(260.dp),
            )
        }
        item {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("< 返回", Modifier.clickable(onClick = onBack), color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { playerState.toggle() }) {
                        Text(if (playing) "暂停" else "播放", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                }
                Text(v.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text("${v.views.ifBlank { "—" }} 播放 · ${v.duration}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                if (!playerState.simulated.value && duration > 0) {
                    Slider(
                        value = position.toFloat().coerceIn(0f, duration.toFloat()),
                        onValueChange = { playerState.seekTo(it.toLong()) },
                        valueRange = 0f..duration.toFloat().coerceAtLeast(1f),
                    )
                    Text(
                        "${formatTime(position)} / ${formatTime(duration)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(v.intro.ifBlank { "暂无简介" }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                SectionTitle("相关推荐")
            }
        }
        items(related) { r ->
            Row(
                Modifier.fillMaxWidth().clickable { onNavigate(Routes.videoDetail(r.sourceId, r.id)) }.padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CoverImage(r.cover, r.name, Modifier.height(70.dp).aspectRatio(16f / 9f))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(r.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${r.views.ifBlank { "—" }} 播放 · ${r.duration}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

private fun formatTime(ms: Long): String {
    val totalSec = ms / 1000
    return "${(totalSec / 60).toString().padStart(2, '0')}:${(totalSec % 60).toString().padStart(2, '0')}"
}
