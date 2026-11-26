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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.platform.LocalDensity
import com.aurorahub.app.core.data.BuiltinData
import com.aurorahub.app.core.data.NovelRepository
import com.aurorahub.app.core.data.model.BookInfo
import com.aurorahub.app.core.data.model.ChapterInfo
import com.aurorahub.app.core.data.model.MediaHistoryItem
import com.aurorahub.app.core.data.model.NovelChapterContent
import com.aurorahub.app.core.data.model.ReaderSettings
import com.aurorahub.app.core.store.LocalStore
import com.aurorahub.app.ui.components.ChipRow
import com.aurorahub.app.ui.components.CoverImage
import com.aurorahub.app.ui.components.LoadingBox
import com.aurorahub.app.ui.components.SectionTitle
import com.aurorahub.app.ui.navigation.Routes
import kotlinx.coroutines.launch
import org.koin.compose.getKoin

// ============================ 书城 ============================

@Composable
fun NovelStoreScreen(onNavigate: (String) -> Unit) {
    val koin = getKoin()
    val repo = remember { koin.get<NovelRepository>() }
    val sources = remember { koin.get<com.aurorahub.app.core.source.SourceManager>() }
    val scope = rememberCoroutineScope()

    val allSources = remember { sources.enabledSources().filter { it.novel != null } }
    var sourceIndex by remember { mutableIntStateOf(0) }
    var groupIndex by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var books by remember { mutableStateOf<List<BookInfo>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    val source = allSources.getOrNull(sourceIndex)
    val groups = remember(source) { source?.novel?.explores?.map { it.name } ?: emptyList() }

    fun load() {
        val s = source ?: run { loading = false; return }
        loading = true
        scope.launch {
            books = repo.explore(s.id, groupIndex)
            loading = false
        }
    }
    LaunchedEffect(sourceIndex, groupIndex) { load() }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("小说书城", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        if (allSources.size > 1) {
            ChipRow(items = allSources.map { it.name }, selectedIndex = sourceIndex, onSelect = {
                sourceIndex = it; groupIndex = 0
            })
            Spacer(Modifier.height(8.dp))
        }
        if (groups.isNotEmpty()) {
            val chipColor = MaterialTheme.colorScheme.surfaceVariant
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                groups.forEachIndexed { i, g ->
                    Text(
                        g,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (i == groupIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .background(chipColor, RoundedCornerShape(20.dp))
                            .clickable { groupIndex = i }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("搜索书名 / 作者") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            Button(onClick = {
                if (query.isBlank()) { load(); return@Button }
                val s = source ?: return@Button
                searching = true
                scope.launch {
                    books = repo.search(s.id, query.trim())
                    searching = false
                }
            }) { Text("搜索") }
        }
        Spacer(Modifier.height(12.dp))
        when {
            loading || searching -> LoadingBox()
            books.isEmpty() -> Text("暂无内容", Modifier.fillMaxWidth().padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                itemsIndexed(books) { _, book -> NovelCard(book) { onNavigate(Routes.novelDetail(book.sourceId, book.id)) } }
            }
        }
    }
}

@Composable
private fun NovelCard(book: BookInfo, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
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
    val koin = getKoin()
    val repo = remember { koin.get<NovelRepository>() }
    val store = remember { koin.get<LocalStore>() }
    val scope = rememberCoroutineScope()

    var book by remember { mutableStateOf<BookInfo?>(null) }
    var toc by remember { mutableStateOf<List<ChapterInfo>>(emptyList()) }

    LaunchedEffect(sourceId, bookId) {
        val b = repo.detail(sourceId, bookId)
        book = b
        toc = repo.toc(sourceId, b)
        store.addHistory(
            MediaHistoryItem(
                MediaHistoryItem.Kind.NOVEL, sourceId, b.id, b.name, b.cover,
                Routes.novelDetail(sourceId, b.id),
                kotlin.time.Clock.System.now().toEpochMilliseconds(),
            )
        )
    }

    val b = book
    if (b == null) { LoadingBox(); return }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("< 返回", Modifier.clickable(onClick = onBack), color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Text(b.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    CoverImage(b.cover, b.name, Modifier.size(width = 110.dp, height = 150.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(b.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("作者：${b.author.ifBlank { "佚名" }}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (b.status.isNotBlank()) Text("状态：${b.status}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("共 ${toc.size} 章", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        Button(onClick = {
                            val idx = store.getProgress("novel:$sourceId:${b.id}") ?: 0
                            onNavigate(Routes.novelReader(sourceId, b.id, idx.coerceIn(0, (toc.size - 1).coerceAtLeast(0))))
                        }) { Text("开始阅读") }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(b.intro.ifBlank { "暂无简介" }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                SectionTitle("目录（${toc.size} 章）")
            }
            itemsIndexed(toc) { i, ch ->
                Text(
                    "${i + 1}. ${ch.title}",
                    Modifier.fillMaxWidth().clickable { onNavigate(Routes.novelReader(sourceId, b.id, ch.index)) }.padding(vertical = 10.dp),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                )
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
    val koin = getKoin()
    val repo = remember { koin.get<NovelRepository>() }
    val store = remember { koin.get<LocalStore>() }
    val settings by store.readerSettings.collectAsState()
    val scope = rememberCoroutineScope()

    var book by remember { mutableStateOf<BookInfo?>(null) }
    var toc by remember { mutableStateOf<List<ChapterInfo>>(emptyList()) }
    var content by remember { mutableStateOf<NovelChapterContent?>(null) }
    var chapterIdx by remember { mutableIntStateOf(chapterIndex) }
    var showSettings by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }

    fun loadChapter(idx: Int) {
        val b = book ?: return
        val ch = toc.getOrNull(idx) ?: return
        loading = true
        chapterIdx = idx
        scope.launch {
            content = repo.content(sourceId, b, ch)
            store.setProgress("novel:$sourceId:${b.id}", idx)
            loading = false
        }
    }

    LaunchedEffect(sourceId, bookId) {
        val b = repo.detail(sourceId, bookId)
        book = b
        toc = repo.toc(sourceId, b)
        loadChapter(chapterIdx.coerceIn(0, (toc.size - 1).coerceAtLeast(0)))
    }

    val bg = readerThemes[settings.themeIndex.coerceIn(0, readerThemes.lastIndex)].first
    val fg = readerThemes[settings.themeIndex.coerceIn(0, readerThemes.lastIndex)].second

    Column(Modifier.fillMaxSize().background(bg)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("<", style = MaterialTheme.typography.titleLarge, color = fg, modifier = Modifier.clickable(onClick = onBack).padding(horizontal = 8.dp))
            Text(
                content?.title ?: toc.getOrNull(chapterIdx)?.title ?: "加载中",
                style = MaterialTheme.typography.bodyMedium, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text("目录", color = fg, modifier = Modifier.clickable { showSettings = !showSettings })
            Spacer(Modifier.width(12.dp))
            Text("设置", color = fg, modifier = Modifier.clickable { showSettings = !showSettings })
        }
        if (showSettings) {
            ReaderSettingsPanel(settings, fg, bg) { newSettings -> store.updateReaderSettings { newSettings } }
        }
        Box(Modifier.weight(1f)) {
            val c = content
            when {
                loading || c == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = fg) }
                settings.verticalMode -> VerticalReader(c, settings, fg, bg)
                else -> PagedReader(c, settings, fg, bg)
            }
        }
        Row(
            Modifier.fillMaxWidth().background(bg).padding(horizontal = 24.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(onClick = {
                if (chapterIdx > 0) loadChapter(chapterIdx - 1)
            }) { Text("上一章", color = fg) }
            Text("${chapterIdx + 1} / ${toc.size}", color = fg, style = MaterialTheme.typography.labelMedium)
            OutlinedButton(onClick = {
                if (chapterIdx < toc.size - 1) loadChapter(chapterIdx + 1)
            }) { Text("下一章", color = fg) }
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

/** 阅读设置面板 */
@Composable
private fun ReaderSettingsPanel(settings: ReaderSettings, fg: Color, bg: Color, onUpdate: (ReaderSettings) -> Unit) {
    Column(Modifier.fillMaxWidth().background(bg.copy(alpha = 0.97f)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("字号", color = fg)
            listOf(14, 18, 22, 26).forEach { size ->
                Text(
                    "$size",
                    color = if (settings.fontSizeSp == size) MaterialTheme.colorScheme.primary else fg,
                    modifier = Modifier.clickable { onUpdate(settings.copy(fontSizeSp = size)) }.padding(horizontal = 6.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            Text("行距", color = fg)
            listOf(24, 30, 36).forEach { lh ->
                Text(
                    "$lh",
                    color = if (settings.lineHeightSp == lh) MaterialTheme.colorScheme.primary else fg,
                    modifier = Modifier.clickable { onUpdate(settings.copy(lineHeightSp = lh)) }.padding(horizontal = 6.dp),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("主题", color = fg)
            readerThemes.forEachIndexed { i, (background, _) ->
                Box(
                    Modifier.size(28.dp).background(background, RoundedCornerShape(8.dp))
                        .clickable { onUpdate(settings.copy(themeIndex = i)) },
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
                    modifier = Modifier.clickable { onUpdate(settings.copy(verticalMode = vertical)) }.padding(horizontal = 6.dp),
                )
            }
        }
    }
}
