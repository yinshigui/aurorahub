package com.aurorahub.app.ui.feature.mine

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aurorahub.app.core.data.model.MediaHistoryItem
import com.aurorahub.app.core.source.SourceManager
import com.aurorahub.app.core.store.LocalStore
import com.aurorahub.app.ui.components.CoverImage
import com.aurorahub.app.ui.components.auroraClickable
import com.aurorahub.app.ui.theme.AuroraRadius
import com.aurorahub.app.ui.theme.AuroraSpacing
import org.koin.compose.getKoin

@Composable
private fun SubScaffold(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().padding(AuroraSpacing.lg)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("< 返回", Modifier.auroraClickable(onClick = onBack), color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(AuroraSpacing.md))
        content()
    }
}

// ============================ 书架 ============================

@Composable
fun BookshelfScreen(onBack: () -> Unit, onNavigate: (String) -> Unit) {
    val koin = getKoin()
    val store = remember { koin.get<LocalStore>() }
    val history by store.history.collectAsState()
    val progress by store.progress.collectAsState()

    val shelf = history.filter { it.kind == MediaHistoryItem.Kind.NOVEL || it.kind == MediaHistoryItem.Kind.COMIC }
        .distinctBy { it.kind.name + it.id }

    SubScaffold("我的书架", onBack) {
        if (shelf.isEmpty()) {
            Text("书架空空如也，去小说/漫画页添加吧", color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@SubScaffold
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(AuroraSpacing.md)) {
            items(shelf) { item ->
                Row(
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, RoundedCornerShape(AuroraRadius.md)).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CoverImage(item.cover, item.name, Modifier.height(84.dp).width(64.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val p = progress["${if (item.kind == MediaHistoryItem.Kind.NOVEL) "novel" else "comic"}:${item.sourceId}:${item.id}"]
                        Text(if (p != null) "已读到第 ${p + 1} 章 / 话" else "未开始", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Button(
                            onClick = { onNavigate(item.detailRoute) },
                            enabled = true,
                            modifier = Modifier.padding(top = 4.dp),
                        ) { Text("续读") }
                    }
                }
            }
        }
    }
}

// ============================ 历史 ============================

@Composable
fun HistoryScreen(onBack: () -> Unit, onNavigate: (String) -> Unit) {
    val koin = getKoin()
    val store = remember { koin.get<LocalStore>() }
    val history by store.history.collectAsState()

    SubScaffold("观看历史", onBack) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm)) {
            OutlinedButton(onClick = { store.clearHistory() }) { Text("清空历史") }
        }
        Spacer(Modifier.height(AuroraSpacing.sm))
        if (history.isEmpty()) {
            Text("暂无足迹", color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@SubScaffold
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(history) { h -> HistoryRow(h) { onNavigate(h.detailRoute) } }
        }
    }
}

// ============================ 收藏 ============================

@Composable
fun FavoritesScreen(onBack: () -> Unit, onNavigate: (String) -> Unit) {
    val koin = getKoin()
    val store = remember { koin.get<LocalStore>() }
    val favorites by store.favorites.collectAsState()

    SubScaffold("我的收藏", onBack) {
        if (favorites.isEmpty()) {
            Text("还没有收藏，点击详情页的收藏按钮试试", color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@SubScaffold
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(favorites) { h -> HistoryRow(h) { onNavigate(h.detailRoute) } }
        }
    }
}

@Composable
private fun HistoryRow(item: MediaHistoryItem, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().auroraClickable(onClick = onClick).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverImage(item.cover, item.name, Modifier.height(64.dp).width(48.dp))
        Column(Modifier.weight(1f)) {
            Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            val kindLabel = when (item.kind) {
                MediaHistoryItem.Kind.NOVEL -> "小说"
                MediaHistoryItem.Kind.COMIC -> "漫画"
                MediaHistoryItem.Kind.VIDEO -> "视频"
                MediaHistoryItem.Kind.LIVE -> "直播"
            }
            Text(kindLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ============================ 源管理 ============================

@Composable
fun SourceManagerScreen(onBack: () -> Unit) {
    val koin = getKoin()
    val sources = remember { koin.get<SourceManager>() }
    val store = remember { koin.get<LocalStore>() }
    val custom by store.customSources.collectAsState()
    var list by remember { mutableStateOf(listOf<com.aurorahub.app.core.source.model.ContentSource>()) }

    LaunchedEffect(custom) {
        sources.sourcesFlow.collect { list = it }
    }

    // R09：新增 / 编辑 / 导入 / 校验 UI 状态
    var editing by remember { mutableStateOf<com.aurorahub.app.core.source.model.ContentSource?>(null) }
    var name by remember { mutableStateOf("") }
    var baseUrl by remember { mutableStateOf("") }
    var charset by remember { mutableStateOf("UTF-8") }
    var complianceNote by remember { mutableStateOf("") }
    var novelRule by remember { mutableStateOf("") }
    var comicRule by remember { mutableStateOf("") }
    var videoRule by remember { mutableStateOf("") }
    var liveRule by remember { mutableStateOf("") }
    var importText by remember { mutableStateOf("") }
    var showImport by remember { mutableStateOf(false) }
    var validationText by remember { mutableStateOf("") }
    var validationTarget by remember { mutableStateOf("") }

    fun startEdit(src: com.aurorahub.app.core.source.model.ContentSource?) {
        editing = src
        name = src?.name.orEmpty()
        baseUrl = src?.baseUrl.orEmpty()
        charset = src?.charset?.takeIf { it.isNotBlank() } ?: "UTF-8"
        complianceNote = src?.complianceNote.orEmpty()
        novelRule = src?.novel?.explores?.firstOrNull()?.rules?.list.orEmpty()
        comicRule = src?.comic?.explores?.firstOrNull()?.rules?.list.orEmpty()
        videoRule = src?.video?.explores?.firstOrNull()?.rules?.list.orEmpty()
        liveRule = src?.live?.explores?.firstOrNull()?.rules?.list.orEmpty()
        validationText = ""
    }

    fun buildSource(): com.aurorahub.app.core.source.model.ContentSource {
        val rules = com.aurorahub.app.core.source.model.RuleSet(
            list = "",
        )
        val url = baseUrl.trim()
        val group = { rule: String ->
            listOf(
                com.aurorahub.app.core.source.model.ExploreGroup(
                    name = "默认分组",
                    url = url,
                    rules = rules.copy(list = rule.trim()),
                ),
            )
        }
        return com.aurorahub.app.core.source.model.ContentSource(
            id = editing?.id?.takeIf { it.isNotBlank() } ?: sources.customId(name.trim()),
            name = name.trim(),
            baseUrl = url,
            charset = charset.trim().ifBlank { "UTF-8" },
            enabled = editing?.enabled ?: true,
            complianceNote = complianceNote.trim().ifBlank { "自定义源 · 请自行确认授权与合规性" },
            novel = if (novelRule.isBlank()) null else com.aurorahub.app.core.source.model.NovelSource(explores = group(novelRule)),
            comic = if (comicRule.isBlank()) null else com.aurorahub.app.core.source.model.ComicSource(explores = group(comicRule)),
            video = if (videoRule.isBlank()) null else com.aurorahub.app.core.source.model.VideoSource(explores = group(videoRule)),
            live = if (liveRule.isBlank()) null else com.aurorahub.app.core.source.model.LiveSource(explores = group(liveRule)),
        )
    }

    SubScaffold("源管理", onBack) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(AuroraSpacing.md)) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm)) {
                    Button(onClick = { startEdit(null) }) { Text("新增源") }
                    OutlinedButton(onClick = { showImport = !showImport }) {
                        Text(if (showImport) "收起导入" else "文本导入")
                    }
                }
            }
            if (showImport) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm)) {
                        Text("粘贴 ContentSource JSON 规则", style = MaterialTheme.typography.bodySmall)
                        OutlinedTextField(
                            value = importText,
                            onValueChange = { importText = it },
                            modifier = Modifier.fillMaxWidth().height(120.dp),
                            placeholder = { Text("{\"id\":\"custom_x\",\"name\":\"...\",\"baseUrl\":\"...\"}") },
                        )
                        Button(onClick = {
                            val parsed = sources.parseSource(importText)
                            if (parsed == null) {
                                validationText = "导入失败：JSON 格式不合法"
                                validationTarget = ""
                            } else {
                                val safe = if (parsed.id.startsWith("custom_")) parsed else parsed.copy(id = sources.customId(parsed.name))
                                startEdit(safe)
                                validationText = "已导入，请确认规则后保存"
                                validationTarget = ""
                            }
                        }) { Text("导入到编辑态") }
                        if (validationText.isNotBlank() && validationTarget.isEmpty()) {
                            Text(validationText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            if (editing != null) {
                item {
                    Column(
                        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(AuroraRadius.md)).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                    ) {
                        Text(
                            if (editing?.id?.startsWith("custom_") == true) "编辑自定义源" else "新增自定义源",
                            fontWeight = FontWeight.Bold,
                        )
                        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("源名称") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = baseUrl, onValueChange = { baseUrl = it }, label = { Text("baseUrl") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = charset, onValueChange = { charset = it }, label = { Text("charset") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = complianceNote, onValueChange = { complianceNote = it }, label = { Text("合规/授权标注") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = novelRule, onValueChange = { novelRule = it }, label = { Text("小说列表规则") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = comicRule, onValueChange = { comicRule = it }, label = { Text("漫画列表规则") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = videoRule, onValueChange = { videoRule = it }, label = { Text("视频列表规则") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = liveRule, onValueChange = { liveRule = it }, label = { Text("直播列表规则") }, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm)) {
                            Button(onClick = {
                                val result = sources.validate(buildSource())
                                validationText = result.summary
                                validationTarget = ""
                            }) { Text("校验规则") }
                            Button(onClick = {
                                val source = buildSource()
                                val result = sources.validate(source)
                                validationText = result.summary
                                validationTarget = ""
                                if (result.ok) {
                                    sources.saveCustom(source)
                                    startEdit(null)
                                }
                            }) { Text("保存") }
                            OutlinedButton(onClick = { startEdit(null) }) { Text("取消") }
                        }
                        if (validationText.isNotBlank() && validationTarget.isEmpty()) {
                            Text(validationText, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            items(list) { src ->
                Column(
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, RoundedCornerShape(AuroraRadius.md)).padding(14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(src.name, fontWeight = FontWeight.SemiBold)
                            Text(src.baseUrl, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Switch(checked = src.enabled, onCheckedChange = { sources.setEnabled(src.id, it) })
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "合规标注：${src.complianceNote.ifBlank { "未标注（自定义源请补充授权说明）" }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    val rulesPreview = listOfNotNull(src.novel, src.comic, src.video, src.live).toString()
                    Text(
                        "规则：$rulesPreview",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm)) {
                        OutlinedButton(onClick = {
                            val result = sources.validate(src)
                            validationText = result.summary
                            validationTarget = src.id
                        }) { Text("校验") }
                        if (src.id.startsWith("custom_")) {
                            OutlinedButton(onClick = { startEdit(src) }) { Text("编辑") }
                            OutlinedButton(onClick = { sources.removeCustom(src.id) }) { Text("删除") }
                        }
                    }
                    if (validationTarget == src.id && validationText.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(validationText, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

// ============================ 设置 ============================

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val koin = getKoin()
    val store = remember { koin.get<LocalStore>() }
    val settings by store.readerSettings.collectAsState()

    SubScaffold("设置", onBack) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("阅读偏好", fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("字号", style = MaterialTheme.typography.bodyMedium)
                listOf(14, 18, 22, 26).forEach { size ->
                    Text(
                        "$size",
                        color = if (settings.fontSizeSp == size) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp))
                            .auroraClickable { store.updateReaderSettings { it.copy(fontSizeSp = size) } }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("阅读模式", style = MaterialTheme.typography.bodyMedium)
                listOf("横翻" to false, "滚动" to true).forEach { (label, vertical) ->
                    Text(
                        label,
                        color = if (settings.verticalMode == vertical) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp))
                            .auroraClickable { store.updateReaderSettings { it.copy(verticalMode = vertical) } }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("阅读主题", style = MaterialTheme.typography.bodyMedium)
                listOf("白", "羊皮纸", "护眼绿", "夜间").forEachIndexed { i, label ->
                    Text(
                        label,
                        color = if (settings.themeIndex == i) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp))
                            .auroraClickable { store.updateReaderSettings { it.copy(themeIndex = i) } }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
            Spacer(Modifier.height(AuroraSpacing.sm))
            Text("数据", fontWeight = FontWeight.Bold)
            OutlinedButton(onClick = { store.clearAllData() }) { Text("清空阅读历史") }
            Text(
                "极光盒 AuroraHub · KMP 三端演示应用",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
