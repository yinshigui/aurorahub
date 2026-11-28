package com.aurorahub.app.ui.feature.mine

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aurorahub.app.core.store.LocalStore
import com.aurorahub.app.ui.components.ErrorBox
import org.koin.compose.koinInject

@Composable
fun MineScreen(onNavigate: (String) -> Unit) {
    // R11：本地写入失败（含 Wasm localStorage 容量超限）在「我的」页给出可见提示
    val store: LocalStore = koinInject()
    val storageWarning by store.storageWarning.collectAsState()
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!storageWarning.isNullOrBlank()) {
            ErrorBox(message = storageWarning.orEmpty(), compact = true)
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(56.dp).background(Color(0xFF7C6BFF), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("极", color = Color.White, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.padding(8.dp))
                Column {
                    Text("极光读者", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("书海遨游中 · 已坚持阅读 1 天", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        MineEntry("我的书架", "小说/漫画阅读进度续读") { onNavigate("mine/shelf") }
        MineEntry("观看历史", "视频与直播足迹") { onNavigate("mine/history") }
        MineEntry("我的收藏", "喜爱的内容一键直达") { onNavigate("mine/favorites") }
        MineEntry("源管理", "启停内容源、查看规则") { onNavigate("mine/sources") }
        MineEntry("设置", "主题、阅读偏好与缓存") { onNavigate("mine/settings") }
    }
}

@Composable
private fun MineEntry(title: String, subtitle: String, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Box(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 20.dp), contentAlignment = Alignment.CenterStart) {
            Column {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
