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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aurorahub.app.core.data.model.VideoInfo
import com.aurorahub.app.core.player.PlayerState
import com.aurorahub.app.core.player.PlayerSurface
import com.aurorahub.app.ui.components.CoverImage
import com.aurorahub.app.ui.components.ErrorBox
import com.aurorahub.app.ui.components.LoadingBox
import com.aurorahub.app.ui.components.SectionTitle
import com.aurorahub.app.ui.components.AuroraTopBar
import com.aurorahub.app.ui.components.LocalAuroraSnackbar
import kotlinx.coroutines.launch
import com.aurorahub.app.ui.components.auroraClickable
import com.aurorahub.app.ui.theme.AuroraRadius
import com.aurorahub.app.ui.theme.AuroraSpacing
import com.aurorahub.app.ui.feature.common.UiState
import com.aurorahub.app.ui.feature.common.dataOrNull
import com.aurorahub.app.ui.feature.common.errorMessage
import com.aurorahub.app.ui.feature.common.usingFallback
import com.aurorahub.app.ui.navigation.Routes
import org.koin.compose.viewmodel.koinViewModel

// ============================ 视频列表 ============================

@Composable
fun VideoListScreen(onNavigate: (String) -> Unit) {
    // M3/R07 + R08：来源/分类状态与业务编排统一由 ViewModel 驱动
    val vm: VideoListViewModel = koinViewModel()
    val stateValue by vm.state.collectAsState()
    val state = stateValue
    val sourceIndex by vm.sourceIndex.collectAsState()
    val groupIndex by vm.groupIndex.collectAsState()
    val groups by vm.groupNames.collectAsState()
    val videos = state.dataOrNull().orEmpty()

    LaunchedEffect(Unit) { vm.ensureLoaded() }

    Column(Modifier.fillMaxSize().padding(AuroraSpacing.lg)) {
        Text("视频影库", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(AuroraSpacing.md))
        if (vm.sourceNames.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm)) {
                vm.sourceNames.forEachIndexed { i, name ->
                    Text(
                        name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (i == sourceIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(AuroraRadius.pill))
                            .auroraClickable { vm.selectSource(i) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
            Spacer(Modifier.height(AuroraSpacing.sm))
        }
        // R08 bug2：分类 chip 点击后实际切换分类并刷新列表
        Row(horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm)) {
            groups.forEachIndexed { i, g ->
                Text(
                    g,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (i == groupIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(AuroraRadius.pill))
                        .auroraClickable { vm.selectGroup(i) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
        Spacer(Modifier.height(AuroraSpacing.md))
        when (state) {
            is UiState.Loading -> LoadingBox()
            is UiState.Error, is UiState.Empty -> ErrorBox(
                message = state.errorMessage(),
                onRetry = { vm.reload() },
            )
            is UiState.Success -> {
                if (state.usingFallback) {
                    ErrorBox(
                        message = state.message,
                        onRetry = { vm.reload() },
                        demoData = true,
                        compact = true,
                    )
                    Spacer(Modifier.height(AuroraSpacing.sm))
                }
                if (videos.isEmpty()) {
                    Text("暂无内容", Modifier.fillMaxWidth().padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(220.dp),
                        horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        itemsIndexed(videos) { _, v ->
                            VideoCard(v) { onNavigate(Routes.videoDetail(v.sourceId, v.id)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoCard(v: VideoInfo, onClick: () -> Unit) {
    Column(Modifier.auroraClickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
            CoverImage(v.cover, v.name, Modifier.fillMaxSize())
            Text(
                v.duration.ifBlank { "" },
                Modifier.align(Alignment.BottomEnd).padding(6.dp).background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(AuroraRadius.xs)).padding(horizontal = 6.dp, vertical = 2.dp),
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
    val vm: VideoDetailViewModel = koinViewModel()
    val stateValue by vm.state.collectAsState()
    val state = stateValue
    val isFavorite by vm.favorite.collectAsState()
    // 播放器交互状态保留在 Composable；业务数据由 ViewModel 提供
    val playerState = remember { PlayerState() }

    LaunchedEffect(sourceId, videoId) { vm.ensureLoaded(sourceId, videoId) }

    when (state) {
        is UiState.Loading -> LoadingBox("解析片源…")
        is UiState.Error, is UiState.Empty -> ErrorBox(
            message = state.errorMessage(),
            onRetry = { vm.reload(sourceId, videoId) },
        )
        is UiState.Success -> {
            val detail = state.data
            val v = detail.video
            val related = detail.related
            val playing by playerState.playing.collectAsState()
            val position by playerState.positionMs.collectAsState()
            val duration by playerState.durationMs.collectAsState()

            Scaffold(
                topBar = {
                    AuroraTopBar(
                        title = v.name,
                        onBack = onBack,
                        actions = {
                            val snackbar = LocalAuroraSnackbar.current
                            val scope = rememberCoroutineScope()
                            IconButton(onClick = {
                                vm.toggleFavorite()
                                scope.launch { snackbar?.showSnackbar(if (isFavorite) "已取消收藏" else "已加入收藏") }
                            }) {
                                Icon(
                                    if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                    contentDescription = if (isFavorite) "取消收藏" else "收藏",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                            IconButton(onClick = { playerState.toggle() }) {
                                Text(if (playing) "暂停" else "播放", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            }
                        },
                    )
                },
                contentWindowInsets = WindowInsets(0),
            ) { innerPadding ->
                LazyColumn(
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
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
                        Column(Modifier.padding(AuroraSpacing.lg)) {
                            if (state.usingFallback || detail.relatedFallback) {
                                ErrorBox(
                                    message = state.message.ifBlank { detail.relatedMessage },
                                    onRetry = { vm.reload(sourceId, videoId) },
                                    demoData = true,
                                    compact = true,
                                )
                                Spacer(Modifier.height(AuroraSpacing.sm))
                            }
                            Spacer(Modifier.height(4.dp))
                            Text("${v.views.ifBlank { "—" }} 播放 · ${v.duration}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(AuroraSpacing.sm))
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
                            Spacer(Modifier.height(AuroraSpacing.sm))
                            Text(v.intro.ifBlank { "暂无简介" }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(AuroraSpacing.sm))
                            SectionTitle("相关推荐")
                        }
                    }
                    items(related) { r ->
                        Row(
                            Modifier.fillMaxWidth().auroraClickable { onNavigate(Routes.videoDetail(r.sourceId, r.id)) }.padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.md),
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
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSec = ms / 1000
    return "${(totalSec / 60).toString().padStart(2, '0')}:${(totalSec % 60).toString().padStart(2, '0')}"
}
