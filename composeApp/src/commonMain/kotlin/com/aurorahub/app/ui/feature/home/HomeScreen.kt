package com.aurorahub.app.ui.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.aurorahub.app.core.data.ComicsRepository
import com.aurorahub.app.core.data.LivesRepository
import com.aurorahub.app.core.data.NovelRepository
import com.aurorahub.app.core.data.VideosRepository
import com.aurorahub.app.core.data.model.BookInfo
import com.aurorahub.app.core.data.model.ComicInfo
import com.aurorahub.app.core.data.model.LiveRoomInfo
import com.aurorahub.app.core.data.model.MediaHistoryItem
import com.aurorahub.app.core.data.model.VideoInfo
import com.aurorahub.app.core.source.SourceManager
import com.aurorahub.app.core.store.LocalStore
import com.aurorahub.app.ui.components.CoverImage
import com.aurorahub.app.ui.components.SectionTitle
import com.aurorahub.app.ui.components.auroraClickable
import com.aurorahub.app.ui.navigation.Routes
import com.aurorahub.app.ui.theme.AuroraLive
import com.aurorahub.app.ui.theme.AuroraRadius
import com.aurorahub.app.ui.theme.AuroraSecondary
import com.aurorahub.app.ui.theme.AuroraSpacing
import kotlinx.coroutines.delay
import org.koin.compose.getKoin

@Composable
fun HomeScreen(onNavigate: (String) -> Unit) {
    val koin = getKoin()
    val novelRepo = remember { koin.get<NovelRepository>() }
    val comicRepo = remember { koin.get<ComicsRepository>() }
    val videoRepo = remember { koin.get<VideosRepository>() }
    val liveRepo = remember { koin.get<LivesRepository>() }
    val store = remember { koin.get<LocalStore>() }
    val sources = remember { koin.get<SourceManager>() }

    var novels by remember { mutableStateOf(emptyList<BookInfo>()) }
    var comics by remember { mutableStateOf(emptyList<ComicInfo>()) }
    var videos by remember { mutableStateOf(emptyList<VideoInfo>()) }
    var lives by remember { mutableStateOf(emptyList<LiveRoomInfo>()) }
    val history by store.history.collectAsState()

    LaunchedEffect(Unit) {
        sources.firstNovel()?.let { novels = novelRepo.explore(it.id, 0) }
        sources.firstComic()?.let { comics = comicRepo.explore(it.id, 0) }
        sources.firstVideo()?.let { videos = videoRepo.explore(it.id, 0) }
        sources.firstLive()?.let { lives = liveRepo.explore(it.id, 0) }
    }

    // 响应式：宽屏放大卡片与横幅，窄屏保持手机端密度
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = AuroraSpacing.screen)) {
        val wide = maxWidth > 720.dp
        val bookTileWidth = if (wide) 132.dp else 104.dp
        val mediaTileWidth = if (wide) 220.dp else 160.dp
        val bannerHeight = if (wide) 200.dp else 150.dp

        LazyColumn(Modifier.fillMaxSize()) {
            item {
                SectionTitle("继续观看")
                val continueItems = history.take(8)
                if (continueItems.isEmpty()) {
                    Text(
                        "暂无足迹，去发现页逛逛吧",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.tileGap)) {
                        items(items = continueItems, key = { h -> "${h.kind.name}|${h.sourceId}|${h.id}" }) { h ->
                            Column(
                                Modifier
                                    .width(bookTileWidth)
                                    .auroraClickable { onNavigate(h.detailRoute) }
                                    .padding(bottom = AuroraSpacing.xs),
                            ) {
                                CoverImage(h.cover, h.name, Modifier.fillMaxWidth().height(84.dp))
                                Spacer(Modifier.height(AuroraSpacing.xs))
                                Text(
                                    h.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                                Text(
                                    when (h.kind) {
                                        MediaHistoryItem.Kind.NOVEL -> "小说"
                                        MediaHistoryItem.Kind.COMIC -> "漫画"
                                        MediaHistoryItem.Kind.VIDEO -> "视频"
                                        MediaHistoryItem.Kind.LIVE -> "直播"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
            item {
                SectionTitle("今日推荐")
                BannerPager(bannersOf(novels.take(3), videos.take(2)), bannerHeight, onNavigate)
            }
            item {
                SectionTitle("热门小说")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.tileGap)) {
                    items(items = novels, key = { b -> "${b.sourceId}|${b.id}" }) { b ->
                        Column(
                            Modifier
                                .width(bookTileWidth)
                                .auroraClickable { onNavigate(Routes.novelDetail(b.sourceId, b.id)) }
                                .padding(bottom = AuroraSpacing.xs),
                        ) {
                            CoverImage(b.cover, b.name, Modifier.fillMaxWidth().height(156.dp))
                            Spacer(Modifier.height(AuroraSpacing.xs))
                            Text(
                                b.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
            item {
                SectionTitle("漫画画廊")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.tileGap)) {
                    items(items = comics, key = { c -> "${c.sourceId}|${c.id}" }) { c ->
                        Column(
                            Modifier
                                .width(bookTileWidth)
                                .auroraClickable { onNavigate(Routes.comicDetail(c.sourceId, c.id)) }
                                .padding(bottom = AuroraSpacing.xs),
                        ) {
                            CoverImage(c.cover, c.name, Modifier.fillMaxWidth().height(156.dp))
                            Spacer(Modifier.height(AuroraSpacing.xs))
                            Text(
                                c.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
            item {
                SectionTitle("精选视频")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.tileGap)) {
                    items(items = videos, key = { v -> "${v.sourceId}|${v.id}" }) { v ->
                        Column(
                            Modifier
                                .width(mediaTileWidth)
                                .auroraClickable { onNavigate(Routes.videoDetail(v.sourceId, v.id)) }
                                .padding(bottom = AuroraSpacing.xs),
                        ) {
                            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
                                CoverImage(v.cover, v.name, Modifier.fillMaxSize())
                            }
                            Spacer(Modifier.height(AuroraSpacing.xs))
                            Text(
                                v.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
            item {
                SectionTitle("直播热榜")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.tileGap)) {
                    items(items = lives, key = { l -> "${l.sourceId}|${l.id}" }) { l ->
                        Column(
                            Modifier
                                .width(mediaTileWidth)
                                .auroraClickable { onNavigate(Routes.liveRoom(l.sourceId, l.id)) }
                                .padding(bottom = AuroraSpacing.xs),
                        ) {
                            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
                                CoverImage(l.cover, l.name, Modifier.fillMaxSize())
                                Text(
                                    "LIVE",
                                    Modifier
                                        .align(Alignment.TopStart)
                                        .padding(AuroraSpacing.sm)
                                        .background(AuroraLive, RoundedCornerShape(AuroraRadius.xs))
                                        .padding(horizontal = AuroraSpacing.xs, vertical = AuroraSpacing.xxs),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                            Spacer(Modifier.height(AuroraSpacing.xs))
                            Text(
                                l.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(AuroraSpacing.section))
            }
        }

        // M3 FAB：最近一次阅读/观看一键续播
        if (history.isNotEmpty()) {
            ExtendedFloatingActionButton(
                onClick = { onNavigate(history.first().detailRoute) },
                icon = { Icon(Icons.Filled.PlayArrow, contentDescription = null) },
                text = { Text("继续「${history.first().name}」") },
                modifier = Modifier.align(Alignment.BottomEnd).padding(AuroraSpacing.xl),
            )
        }
    }
}

@Composable
private fun BannerPager(
    items: List<BannerItem>,
    height: androidx.compose.ui.unit.Dp,
    onNavigate: (String) -> Unit,
) {
    if (items.isEmpty()) return
    val pagerState = rememberPagerState(pageCount = { items.size })
    LaunchedEffect(items.size) {
        while (true) {
            delay(4000)
            pagerState.animateScrollToPage((pagerState.currentPage + 1) % items.size)
        }
    }
    HorizontalPager(state = pagerState, modifier = Modifier.fillMaxWidth().height(height)) { i ->
        val item = items[i]
        Box(Modifier.fillMaxSize().auroraClickable { onNavigate(item.route) }) {
            AsyncImage(
                model = item.cover,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))),
                ),
            )
            Column(Modifier.align(Alignment.BottomStart).padding(AuroraSpacing.lg)) {
                Text(
                    item.tag,
                    style = MaterialTheme.typography.labelSmall,
                    color = AuroraSecondary,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(AuroraSpacing.xxs))
                Text(
                    item.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    item.sub,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.82f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private data class BannerItem(val cover: String, val title: String, val sub: String, val tag: String, val route: String)

private fun bannersOf(novels: List<BookInfo>, videos: List<VideoInfo>): List<BannerItem> =
    novels.map { BannerItem(it.cover, it.name, it.author.ifBlank { "小说推荐" }, "小说", Routes.novelDetail(it.sourceId, it.id)) } +
        videos.map { BannerItem(it.cover, it.name, it.intro, "视频", Routes.videoDetail(it.sourceId, it.id)) }
