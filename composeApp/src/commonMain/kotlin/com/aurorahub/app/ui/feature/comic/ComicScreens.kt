package com.aurorahub.app.ui.feature.comic

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.aurorahub.app.ui.components.AuroraTopBar
import com.aurorahub.app.ui.components.LocalAuroraSnackbar
import kotlinx.coroutines.launch
import com.aurorahub.app.ui.components.CoverImage
import com.aurorahub.app.ui.components.ErrorBox
import com.aurorahub.app.ui.components.LoadingBox
import com.aurorahub.app.ui.components.SectionTitle
import com.aurorahub.app.ui.components.auroraClickable
import com.aurorahub.app.ui.theme.AuroraRadius
import com.aurorahub.app.ui.theme.AuroraSpacing
import com.aurorahub.app.ui.feature.common.UiState
import com.aurorahub.app.ui.feature.common.dataOrNull
import com.aurorahub.app.ui.feature.common.errorMessage
import com.aurorahub.app.ui.feature.common.usingFallback
import com.aurorahub.app.ui.navigation.Routes
import org.koin.compose.viewmodel.koinViewModel

// ============================ 漫画库 ============================

@Composable
fun ComicStoreScreen(onNavigate: (String) -> Unit) {
    val vm: ComicStoreViewModel = koinViewModel()
    val stateValue by vm.state.collectAsState()
    val state = stateValue
    val sourceIndex by vm.sourceIndex.collectAsState()
    val groupIndex by vm.groupIndex.collectAsState()
    val query by vm.query.collectAsState()
    val groups by vm.groupNames.collectAsState()
    val comics = state.dataOrNull().orEmpty()

    LaunchedEffect(Unit) { vm.ensureLoaded() }

    Column(Modifier.fillMaxSize().padding(AuroraSpacing.lg)) {
        Text("漫画画廊", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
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
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm)) {
            OutlinedTextField(
                value = query,
                onValueChange = { vm.setQuery(it) },
                placeholder = { Text("搜索漫画") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            Button(onClick = { vm.search() }) { Text("搜索") }
        }
        Spacer(Modifier.height(AuroraSpacing.sm))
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
            is UiState.Error, is UiState.Empty -> ErrorBox(message = state.errorMessage(), onRetry = { vm.reload() })
            is UiState.Success -> {
                if (state.usingFallback) {
                    ErrorBox(message = state.message, onRetry = { vm.reload() }, demoData = true, compact = true)
                    Spacer(Modifier.height(AuroraSpacing.sm))
                }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(110.dp),
                    horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    itemsIndexed(comics) { _, comic ->
                        Column(Modifier.auroraClickable { onNavigate(Routes.comicDetail(comic.sourceId, comic.id)) }) {
                            CoverImage(comic.cover, comic.name, Modifier.fillMaxWidth().height(150.dp))
                            Spacer(Modifier.height(6.dp))
                            Text(comic.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(comic.author.ifBlank { " " }, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

// ============================ 详情 ============================

@Composable
fun ComicDetailScreen(sourceId: String, comicId: String, onBack: () -> Unit, onNavigate: (String) -> Unit) {
    val vm: ComicDetailViewModel = koinViewModel()
    val stateValue by vm.state.collectAsState()
    val state = stateValue
    val isFavorite by vm.favorite.collectAsState()

    LaunchedEffect(sourceId, comicId) { vm.ensureLoaded(sourceId, comicId) }

    when (state) {
        is UiState.Loading -> LoadingBox()
        is UiState.Error, is UiState.Empty -> ErrorBox(message = state.errorMessage(), onRetry = { vm.reload(sourceId, comicId) })
        is UiState.Success -> {
            val detail = state.data
            val c = detail.comic
            val chapters = detail.chapters
            Scaffold(
                topBar = {
                    AuroraTopBar(
                        title = c.name,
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
                        },
                    )
                },
                contentWindowInsets = WindowInsets(0),
            ) { innerPadding ->
                LazyColumn(
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 16.dp),
                ) {
                    item {
                        if (state.usingFallback || detail.chaptersFallback) {
                            ErrorBox(
                                message = state.message.ifBlank { detail.chaptersMessage },
                                onRetry = { vm.reload(sourceId, comicId) },
                                demoData = true,
                                compact = true,
                            )
                            Spacer(Modifier.height(AuroraSpacing.sm))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            CoverImage(c.cover, c.name, Modifier.size(width = 110.dp, height = 150.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(c.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text("作者：${c.author.ifBlank { "佚名" }}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("共 ${chapters.size} 话", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(4.dp))
                                Button(onClick = { onNavigate(Routes.comicReader(sourceId, c.id, 0)) }) { Text("开始阅读") }
                            }
                        }
                        Spacer(Modifier.height(AuroraSpacing.md))
                        Text(c.intro.ifBlank { "暂无简介" }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(AuroraSpacing.sm))
                        SectionTitle("章节")
                    }
                    items(chapters) { ch ->
                        Text(
                            "${ch.index + 1}. ${ch.title}",
                            Modifier.fillMaxWidth().auroraClickable { onNavigate(Routes.comicReader(sourceId, c.id, ch.index)) }.padding(vertical = 10.dp),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

// ============================ 阅读器 ============================

@Composable
fun ComicReaderScreen(sourceId: String, comicId: String, chapterIndex: Int, onBack: () -> Unit) {
    val vm: ComicReaderViewModel = koinViewModel()
    val stateValue by vm.state.collectAsState()
    val state = stateValue
    // 翻页/滚动模式属于纯 UI 状态，按 M3 取舍保留在 Composable
    var vertical by remember { mutableStateOf(true) }

    LaunchedEffect(sourceId, comicId, chapterIndex) { vm.ensureLoaded(sourceId, comicId, chapterIndex) }

    when (state) {
        is UiState.Loading -> LoadingBox("加载漫画页…")
        is UiState.Error, is UiState.Empty -> ErrorBox(
            message = state.errorMessage(),
            onRetry = { vm.reload(sourceId, comicId, chapterIndex) },
        )
        is UiState.Success -> {
            val data = state.data
            val pages = data.pages
            val chapterTitle = data.chapters.getOrNull(data.chapterIndex)?.title.orEmpty()
            Scaffold(
                topBar = {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("<", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.auroraClickable(onClick = onBack).padding(horizontal = 8.dp))
                        Text("${data.comic.name} · $chapterTitle", Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (vertical) "切换翻页" else "切换滚动",
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.auroraClickable { vertical = !vertical }.padding(horizontal = 8.dp),
                        )
                    }
                },
                contentWindowInsets = WindowInsets(0),
            ) { innerPadding ->
                Box(Modifier.fillMaxSize().padding(innerPadding)) {
                    if (state.usingFallback || data.pagesFallback) {
                        ErrorBox(
                            message = state.message.ifBlank { data.pagesMessage },
                            onRetry = { vm.reload(sourceId, comicId, data.chapterIndex) },
                            demoData = true,
                            compact = true,
                        )
                    }
                    if (pages.isEmpty()) {
                        LoadingBox("解析页面图源…")
                    } else if (vertical) {
                        LazyColumn(Modifier.fillMaxSize()) {
                            items(pages.size) { i ->
                                AsyncImage(
                                    model = pages[i],
                                    contentDescription = "第${i + 1}页",
                                    contentScale = ContentScale.FillWidth,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    } else {
                        val pagerState = rememberPagerState(pageCount = { pages.size })
                        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { i ->
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                AsyncImage(
                                    model = pages[i],
                                    contentDescription = "第${i + 1}页",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                Text("${i + 1} / ${pages.size}", Modifier.align(Alignment.BottomCenter).padding(10.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
