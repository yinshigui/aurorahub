package com.aurorahub.app.ui.feature.live

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aurorahub.app.core.data.model.LiveRoomInfo
import com.aurorahub.app.core.player.PlayerState
import com.aurorahub.app.core.player.PlayerSurface
import com.aurorahub.app.ui.components.CoverImage
import com.aurorahub.app.ui.components.ErrorBox
import com.aurorahub.app.ui.components.auroraClickable
import com.aurorahub.app.ui.theme.AuroraLive
import com.aurorahub.app.ui.theme.AuroraRadius
import com.aurorahub.app.ui.theme.AuroraSpacing
import com.aurorahub.app.ui.components.LoadingBox
import com.aurorahub.app.ui.feature.common.UiState
import com.aurorahub.app.ui.feature.common.dataOrNull
import com.aurorahub.app.ui.feature.common.errorMessage
import com.aurorahub.app.ui.feature.common.usingFallback
import com.aurorahub.app.ui.navigation.Routes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import kotlin.random.Random

// ============================ 直播列表 ============================

@Composable
fun LiveListScreen(onNavigate: (String) -> Unit) {
    val vm: LiveListViewModel = koinViewModel()
    val stateValue by vm.state.collectAsState()
    val state = stateValue
    val rooms = state.dataOrNull().orEmpty()

    LaunchedEffect(Unit) { vm.ensureLoaded() }

    Column(Modifier.fillMaxSize().padding(AuroraSpacing.lg)) {
        Text("星光直播", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("真实公共 HLS 测试流 · 弹幕互动", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    columns = GridCells.Adaptive(220.dp),
                    horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    itemsIndexed(rooms) { _, room -> LiveCard(room) { onNavigate(Routes.liveRoom(room.sourceId, room.id)) } }
                }
            }
        }
    }
}

@Composable
private fun LiveCard(room: LiveRoomInfo, onClick: () -> Unit) {
    Column(Modifier.auroraClickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
            CoverImage(room.cover, room.name, Modifier.fillMaxSize())
            Row(
                Modifier.align(Alignment.TopStart).padding(6.dp).background(AuroraLive, RoundedCornerShape(AuroraRadius.xs)).padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(6.dp).background(Color.White, CircleShape))
                Spacer(Modifier.width(4.dp))
                Text("LIVE", color = Color.White, style = MaterialTheme.typography.labelSmall)
            }
            Text(
                "${room.viewers.ifBlank { "—" }} 人观看",
                Modifier.align(Alignment.BottomEnd).padding(6.dp).background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(AuroraRadius.xs)).padding(horizontal = 6.dp, vertical = 2.dp),
                color = Color.White, style = MaterialTheme.typography.labelSmall,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(room.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(room.category.ifBlank { "综合" }, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ============================ 直播间 ============================

private val danmakuPool = listOf(
    "主播太强了！", "前排围观", "666666", "这波操作满分", "来了来了", "画面好清晰",
    "主播加油！", "刚才那是神操作吧", "老粉了每天准时蹲", "灯光很棒", "什么背景音乐？", "弹幕护体",
)
private val botNames = listOf("星尘", "路过的小明", "夜航星", "拾光者", "风与自由", "打工人小王", "奶茶三分糖", "极光旅人")
private val gifts = listOf("火箭" to "火箭", "爱心" to "爱心", "灯塔" to "灯塔", "金话筒" to "金话筒")

private data class Danmaku(val id: Int, val text: String, val track: Int)

@Composable
fun LiveRoomScreen(sourceId: String, roomId: String, onBack: () -> Unit) {
    val vm: LiveRoomViewModel = koinViewModel()
    val stateValue by vm.state.collectAsState()
    val state = stateValue
    val scope = rememberCoroutineScope()
    val playerState = remember { PlayerState() }

    var followed by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var welcomeAdded by remember { mutableStateOf(false) }
    val chat = remember { mutableStateListOf<Pair<String, String>>() } // name to message

    val danmaku = remember { mutableStateListOf<Danmaku>() }
    var danmakuId by remember { mutableIntStateOf(0) }

    LaunchedEffect(sourceId, roomId) { vm.ensureLoaded(sourceId, roomId) }

    LaunchedEffect(state) {
        if (welcomeAdded) return@LaunchedEffect
        val loaded = state.dataOrNull() ?: return@LaunchedEffect
        welcomeAdded = true
        chat += botNames.random() to "欢迎进入「${loaded.name}」直播间～"
    }

    // 弹幕生成 / 机器人聊天为本地模拟（Q6），仍保留在 Composable
    val roomReady = state.dataOrNull() != null
    LaunchedEffect(roomReady) {
        if (!roomReady) return@LaunchedEffect
        while (true) {
            delay(Random.nextLong(1200, 2600))
            if (danmaku.size < 12) {
                danmaku += Danmaku(danmakuId++, danmakuPool.random(), Random.nextInt(3))
            }
        }
    }
    LaunchedEffect(roomReady) {
        if (!roomReady) return@LaunchedEffect
        while (true) {
            delay(Random.nextLong(2500, 5000))
            chat += botNames.random() to danmakuPool.random()
            if (chat.size > 60) chat.removeRange(0, 20)
        }
    }

    val r = state.dataOrNull()
    if (r == null) {
        when (state) {
            is UiState.Error, is UiState.Empty -> ErrorBox(
                message = state.errorMessage(),
                onRetry = { vm.retry(sourceId, roomId) },
            )
            else -> LoadingBox("连接直播间…")
        }
        return
    }

    Scaffold(
        bottomBar = {
            Column {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    gifts.forEach { (name, _) ->
                        Text(
                            name,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(AuroraRadius.pill))
                                .auroraClickable {
                                    chat += "我" to "送出了「$name」礼物"
                                    scope.launch {
                                        repeat(3) {
                                            danmaku += Danmaku(danmakuId++, "礼物特效：$name 送出！", Random.nextInt(3))
                                            delay(500)
                                        }
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
                Row(
                    Modifier.fillMaxWidth().imePadding().padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        placeholder = { Text("说点什么…") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Button(onClick = {
                        if (input.isBlank()) return@Button
                        chat += "我" to input.trim()
                        input = ""
                        chat += botNames.random() to listOf("说得对！", "同意 +1", "哈哈哈", "支持主播", "有道理") [Random.nextInt(5)]
                    }) { Text("发送") }
                }
            }
        },
        contentWindowInsets = WindowInsets(0),
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            // 播放器 + 弹幕层（顶部半透明信息栏叠加在播放器上）
            Box(Modifier.fillMaxWidth().height(280.dp)) {
                PlayerSurface(
                    url = r.streamUrl.ifBlank { roomId },
                    isLive = true,
                    poster = r.cover,
                    state = playerState,
                    modifier = Modifier.fillMaxSize(),
                )
                danmaku.forEach { d ->
                    androidx.compose.runtime.key(d.id) { DanmakuTrack(d) { danmaku.remove(d) } }
                }
                Row(
                    Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.35f)).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("<", color = Color.White, style = MaterialTheme.typography.titleLarge, modifier = Modifier.auroraClickable(onClick = onBack).padding(horizontal = 6.dp))
                    Column {
                        Text(r.name, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${r.viewers.ifBlank { "—" }} 观看 · ${r.category.ifBlank { "综合" }}", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall)
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        if (followed) "已关注" else "关注",
                        color = Color.White,
                        modifier = Modifier
                            .background(if (followed) Color.White.copy(alpha = 0.25f) else AuroraLive, RoundedCornerShape(AuroraRadius.pill))
                            .auroraClickable { followed = !followed }
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }

            // 聊天列表
            LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(chat) { (name, msg) ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(name, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                        Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
                item { Spacer(Modifier.height(AuroraSpacing.sm)) }
            }
        }
    }
}

@Composable
private fun DanmakuTrack(d: Danmaku, onEnd: () -> Unit) {
    val x = remember { Animatable(1.2f) }
    LaunchedEffect(d.id) {
        x.animateTo(-0.4f, tween(durationMillis = 9000, easing = LinearEasing))
        onEnd()
    }
    Text(
        d.text,
        color = Color.White,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier
            .alpha(0.9f)
            .offset(x = (x.value * 400).dp, y = (24 + d.track * 28).dp)
            .background(Color.Black.copy(alpha = 0.3f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}
