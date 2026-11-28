package com.aurorahub.app.ui.feature.novel

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.platform.LocalDensity
import com.aurorahub.app.core.data.model.BookInfo
import com.aurorahub.app.core.data.model.ChapterInfo
import com.aurorahub.app.core.data.model.NovelChapterContent
import com.aurorahub.app.core.data.model.ReaderSettings
import com.aurorahub.app.ui.components.AuroraTopBar
import com.aurorahub.app.ui.components.ChipRow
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

// ============================ 书城 ============================

@Composable
fun NovelStoreScreen(onNavigate: (String) -> Unit) {
    // M3/R07：业务编排下沉到 ViewModel，UI 只消费 UiState
    val vm: NovelStoreViewModel = koinViewModel()
    val viewState by vm.viewState.collectAsState()
    val query by vm.query.collectAsState()
    val sourceIndex by vm.sourceIndex.collectAsState()
    val groupIndex by vm.groupIndex.collectAsState()
    val groups by vm.groupNames.collectAsState()
    val state = viewState.state
    val books = state.dataOrNull().orEmpty()

    LaunchedEffect(Unit) { vm.ensureLoaded() }

    Column(Modifier.fillMaxSize().padding(AuroraSpacing.lg)) {
        Text("小说书城", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(AuroraSpacing.md))
        if (vm.sourceNames.size > 1) {
            ChipRow(items = vm.sourceNames, selectedIndex = sourceIndex, onSelect = { vm.selectSource(it) })
            Spacer(Modifier.height(AuroraSpacing.sm))
        }
        if (groups.isNotEmpty()) {
            val chipColor = MaterialTheme.colorScheme.surfaceVariant
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm)) {
                groups.forEachIndexed { i, g ->
                    Text(
                        g,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (i == groupIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .background(chipColor, RoundedCornerShape(AuroraRadius.pill))
                            .auroraClickable { vm.selectGroup(i) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
            Spacer(Modifier.height(AuroraSpacing.sm))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm)) {
            OutlinedTextField(
                value = query,
                onValueChange = { vm.setQuery(it) },
                placeholder = { Text("搜索书名 / 作者") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            Button(onClick = { vm.search() }) { Text("搜索") }
        }
        Spacer(Modifier.height(AuroraSpacing.md))
        when (state) {
            is UiState.Loading -> LoadingBox()
            is UiState.Error -> ErrorBox(message = state.errorMessage(), onRetry = { vm.reload() })
            is UiState.Empty -> Text(
                state.errorMessage(),
                Modifier.fillMaxWidth().padding(24.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            is UiState.Success -> {
                // M2 的错误可见化在 ViewModel 化后继续工作
                if (state.usingFallback) {
                    ErrorBox(
                        message = state.message,
                        onRetry = { vm.reload() },
                        demoData = true,
                        compact = true,
                    )
                    Spacer(Modifier.height(AuroraSpacing.sm))
                }
                if (books.isEmpty()) {
                    Text("暂无内容", Modifier.fillMaxWidth().padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(AuroraSpacing.md)) {
                        itemsIndexed(books) { _, book ->
                            NovelCard(book) { onNavigate(Routes.novelDetail(book.sourceId, book.id)) }
                        }
                        // R08：触底追加后续分组；没有更多时明确提示
                        item {
                            when {
                                viewState.hasMore && !viewState.loadingMore -> {
                                    LaunchedEffect(books.size) { vm.loadMore() }
                                    Text("加载中…", Modifier.fillMaxWidth().padding(12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                viewState.loadingMore -> Text(
                                    "加载中…", Modifier.fillMaxWidth().padding(12.dp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                else -> Text(
                                    "没有更多了", Modifier.fillMaxWidth().padding(12.dp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NovelCard(book: BookInfo, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, RoundedCornerShape(AuroraRadius.md)).auroraClickable(onClick = onClick).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.md),
    ) {
        CoverImage(book.cover, book.name, Modifier.size(width = 80.dp, height = 108.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(book.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${book.author} · ${book.sourceId.substringAfter("builtin_").take(10)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                book.intro.ifBlank { "简介暂无" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            if (book.status.isNotBlank()) {
                Text(book.status, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

// ============================ 详情 ============================

@Composable
fun NovelDetailScreen(sourceId: String, bookId: String, onBack: () -> Unit, onNavigate: (String) -> Unit) {
    val vm: NovelDetailViewModel = koinViewModel()
    val stateValue by vm.uiState.collectAsState()
    val state = stateValue
    val isFavorite by vm.favorite.collectAsState()

    LaunchedEffect(sourceId, bookId) { vm.ensureLoaded(sourceId, bookId) }

    when (state) {
        is UiState.Loading -> LoadingBox()
        is UiState.Error, is UiState.Empty -> ErrorBox(
            message = state.errorMessage(),
            onRetry = { vm.load(sourceId, bookId) },
        )
        is UiState.Success -> {
            val detail = state.data
            val b = detail.book
            val toc = detail.toc
            Scaffold(
                topBar = {
                    AuroraTopBar(
                        title = b.name,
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
                // 外层 App.kt Scaffold 已消费 systemBars，内层不再叠加
                contentWindowInsets = WindowInsets(0),
            ) { innerPadding ->
                LazyColumn(
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 16.dp),
                ) {
                    item {
                        if (state.usingFallback || detail.tocFallback) {
                            ErrorBox(
                                message = state.message.ifBlank { detail.tocMessage },
                                onRetry = { vm.load(sourceId, bookId) },
                                demoData = true,
                                compact = true,
                            )
                            Spacer(Modifier.height(AuroraSpacing.sm))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            CoverImage(b.cover, b.name, Modifier.size(width = 110.dp, height = 150.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(b.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text("作者：${b.author.ifBlank { "佚名" }}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (b.status.isNotBlank()) Text("状态：${b.status}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("共 ${toc.size} 章", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(4.dp))
                                Button(onClick = {
                                    val idx = vm.readingChapter(sourceId, b.id)
                                    onNavigate(Routes.novelReader(sourceId, b.id, idx.coerceIn(0, (toc.size - 1).coerceAtLeast(0))))
                                }) { Text("开始阅读") }
                            }
                        }
                        Spacer(Modifier.height(AuroraSpacing.md))
                        Text(b.intro.ifBlank { "暂无简介" }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(AuroraSpacing.sm))
                        SectionTitle("目录（${toc.size} 章）")
                    }
                    itemsIndexed(items = toc, key = { i, ch -> "$i|${ch.url}" }) { i, ch ->
                        Text(
                            "${i + 1}. ${ch.title}",
                            Modifier.fillMaxWidth().auroraClickable { onNavigate(Routes.novelReader(sourceId, b.id, ch.index)) }.padding(vertical = 10.dp),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

// ============================ 阅读器 ============================

private val readerThemes = listOf(
    Color(0xFFFFF8F0) to Color(0xFF33302B), // 白
    Color(0xFFF5ECD7) to Color(0xFF4A3F2A), // 羊皮纸
    Color(0xFFE3EFE3) to Color(0xFF2E3B2E), // 护眼绿
    Color(0xFF161A20) to Color(0xFF9AA3B5), // 夜间
)

@Composable
fun NovelReaderScreen(sourceId: String, bookId: String, chapterIndex: Int, onBack: () -> Unit) {
    val vm: NovelReaderViewModel = koinViewModel()
    val viewState by vm.viewState.collectAsState()
    val settings by vm.settings.collectAsState()
    // R08：目录与设置是两个独立面板，不能再共用 showSettings
    var showToc by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    val state = viewState.state
    val data = state.dataOrNull()

    LaunchedEffect(sourceId, bookId) { vm.ensureLoaded(sourceId, bookId, chapterIndex) }

    val bg = readerThemes[settings.themeIndex.coerceIn(0, readerThemes.lastIndex)].first
    val fg = readerThemes[settings.themeIndex.coerceIn(0, readerThemes.lastIndex)].second

    Scaffold(
        topBar = {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("<", style = MaterialTheme.typography.titleLarge, color = fg, modifier = Modifier.auroraClickable(onClick = onBack).padding(horizontal = 8.dp))
                Text(
                    data?.content?.title ?: data?.toc?.getOrNull(data.chapterIndex)?.title ?: "加载中",
                    style = MaterialTheme.typography.bodyMedium, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text("目录", color = fg, modifier = Modifier.auroraClickable {
                    if (data != null) showToc = !showToc
                })
                Spacer(Modifier.width(12.dp))
                Text("设置", color = fg, modifier = Modifier.auroraClickable {
                    showSettings = !showSettings
                    if (showSettings) showToc = false
                })
            }
        },
        bottomBar = {
            if (data != null) {
                Row(
                    Modifier.fillMaxWidth().background(bg).padding(horizontal = 24.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(onClick = {
                        if (data.chapterIndex > 0) vm.selectChapter(data.chapterIndex - 1)
                    }) { Text("上一章", color = fg) }
                    Text("${data.chapterIndex + 1} / ${data.toc.size}", color = fg, style = MaterialTheme.typography.labelMedium)
                    OutlinedButton(onClick = {
                        if (data.chapterIndex < data.toc.size - 1) vm.selectChapter(data.chapterIndex + 1)
                    }) { Text("下一章", color = fg) }
                }
            }
        },
        containerColor = bg,
        contentWindowInsets = WindowInsets(0),
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            when {
                state is UiState.Error || state is UiState.Empty -> ErrorBox(
                    message = state.errorMessage(),
                    onRetry = { vm.retry(sourceId, bookId, chapterIndex) },
                )
                data == null || viewState.switchingChapter -> Box(
                    Modifier.fillMaxSize(), contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator(color = fg) }
                else -> {
                    if (data.contentFallback) {
                        ErrorBox(
                            message = data.contentMessage,
                            onRetry = { vm.retry(sourceId, bookId, data.chapterIndex) },
                            demoData = true,
                            compact = true,
                        )
                    }
                    if (settings.verticalMode) VerticalReader(data.content, settings, fg, bg)
                    else PagedReader(data.content, settings, fg, bg)
                }
            }
            if (showToc && data != null) {
                ReaderTocPanel(data.toc, data.chapterIndex, fg, bg, onPick = { idx ->
                    showToc = false
                    vm.selectChapter(idx)
                })
            }
            if (showSettings) {
                ReaderSettingsPanel(settings, fg, bg) { newSettings -> vm.updateSettings(newSettings) }
            }
        }
    }
}

/** 竖排滚动模式 */
@Composable
private fun VerticalReader(c: NovelChapterContent, settings: ReaderSettings, fg: Color, bg: Color) {
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        itemsIndexed(c.paragraphs) { _, p ->
            Text(
                p,
                color = fg,
                fontSize = settings.fontSizeSp.sp,
                lineHeight = settings.lineHeightSp.sp,
                modifier = Modifier.padding(vertical = 6.dp),
            )
        }
        item { Spacer(Modifier.height(40.dp)) }
    }
}

/** 横翻分页模式：TextMeasurer 实测分页 */
@Composable
private fun PagedReader(c: NovelChapterContent, settings: ReaderSettings, fg: Color, bg: Color) {
    val fullText = remember(c) { c.paragraphs.joinToString("\n\n") }
    val style = remember(settings) {
        TextStyle(fontSize = settings.fontSizeSp.sp, lineHeight = settings.lineHeightSp.sp, color = fg)
    }
    var pages by remember(c, settings) { mutableStateOf(listOf("载入中…")) }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pagerState = rememberPagerState(pageCount = { pages.size })
        val widthPx = with(density) { (maxWidth - 48.dp).toPx() }.toInt()
        val heightPx = with(density) { (maxHeight - 12.dp).toPx() }

        LaunchedEffect(fullText, settings, widthPx) {
            val layout = measurer.measure(
                text = AnnotatedString(fullText),
                style = style,
                maxLines = Int.MAX_VALUE,
                softWrap = true,
                constraints = Constraints(maxWidth = widthPx),
            )
            pages = buildList {
                if (layout.lineCount == 0) { add(fullText); return@buildList }
                var startLine = 0
                var pageTop = layout.getLineTop(0)
                for (line in 0 until layout.lineCount) {
                    val bottom = layout.getLineBottom(line)
                    if (bottom - pageTop > heightPx && line > startLine) {
                        add(fullText.substring(layout.getLineStart(startLine), layout.getLineEnd(line - 1)).trim('\n'))
                        startLine = line
                        pageTop = layout.getLineTop(line)
                    }
                }
                add(fullText.substring(layout.getLineStart(startLine)).trim('\n'))
            }.filter { it.isNotBlank() }.ifEmpty { listOf(fullText) }
            if (pagerState.currentPage >= pages.size) pagerState.scrollToPage(0)
        }

        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { pageIdx ->
            Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 6.dp)) {
                Text(pages.getOrElse(pageIdx) { "" }, color = fg, style = style)
            }
        }
        Text(
            "${pagerState.currentPage + 1} / ${pages.size}",
            Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp),
            color = fg.copy(alpha = 0.6f), fontSize = 12.sp,
        )
    }
}

/** R08：章节目录面板——当前章高亮，点击直接跳章 */
@Composable
private fun ReaderTocPanel(
    chapters: List<ChapterInfo>,
    currentIndex: Int,
    fg: Color,
    bg: Color,
    onPick: (Int) -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().height(260.dp).background(bg.copy(alpha = 0.98f)).padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text("章节目录（${chapters.size} 章）", color = fg, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            itemsIndexed(chapters) { i, ch ->
                val selected = i == currentIndex
                Text(
                    "${i + 1}. ${ch.title}",
                    color = if (selected) MaterialTheme.colorScheme.primary else fg,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent,
                            RoundedCornerShape(6.dp),
                        )
                        .auroraClickable { onPick(i) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                )
            }
        }
    }
}

/** 阅读设置面板 */
@Composable
private fun ReaderSettingsPanel(settings: ReaderSettings, fg: Color, bg: Color, onUpdate: (ReaderSettings) -> Unit) {
    Column(Modifier.fillMaxWidth().background(bg.copy(alpha = 0.97f)).padding(AuroraSpacing.lg), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.md)) {
            Text("字号", color = fg)
            listOf(14, 18, 22, 26).forEach { size ->
                Text(
                    "$size",
                    color = if (settings.fontSizeSp == size) MaterialTheme.colorScheme.primary else fg,
                    modifier = Modifier.auroraClickable { onUpdate(settings.copy(fontSizeSp = size)) }.padding(horizontal = 6.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            Text("行距", color = fg)
            listOf(24, 30, 36).forEach { lh ->
                Text(
                    "$lh",
                    color = if (settings.lineHeightSp == lh) MaterialTheme.colorScheme.primary else fg,
                    modifier = Modifier.auroraClickable { onUpdate(settings.copy(lineHeightSp = lh)) }.padding(horizontal = 6.dp),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.md), verticalAlignment = Alignment.CenterVertically) {
            Text("主题", color = fg)
            readerThemes.forEachIndexed { i, (background, _) ->
                Box(
                    Modifier.size(28.dp).background(background, RoundedCornerShape(8.dp))
                        .auroraClickable { onUpdate(settings.copy(themeIndex = i)) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (settings.themeIndex == i) Text("✓", color = fg, fontSize = 14.sp)
                }
            }
            Spacer(Modifier.width(8.dp))
            Text("翻页", color = fg)
            listOf("横翻" to false, "滚动" to true).forEach { (label, vertical) ->
                Text(
                    label,
                    color = if (settings.verticalMode == vertical) MaterialTheme.colorScheme.primary else fg,
                    modifier = Modifier.auroraClickable { onUpdate(settings.copy(verticalMode = vertical)) }.padding(horizontal = 6.dp),
                )
            }
        }
    }
}
