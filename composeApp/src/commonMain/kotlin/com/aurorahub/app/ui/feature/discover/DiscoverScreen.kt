package com.aurorahub.app.ui.feature.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.aurorahub.app.ui.components.ScreenHeader
import com.aurorahub.app.ui.theme.AuroraPrimary
import com.aurorahub.app.ui.theme.AuroraRadius
import com.aurorahub.app.ui.theme.AuroraSecondary
import com.aurorahub.app.ui.theme.AuroraSpacing
import com.aurorahub.app.ui.theme.AuroraTertiary
import com.aurorahub.app.ui.theme.AuroraWarning

@Composable
fun DiscoverScreen(onNavigate: (String) -> Unit) {
    Column(Modifier.fillMaxSize().padding(AuroraSpacing.lg)) {
        ScreenHeader(
            title = "发现",
            subtitle = "四大内容频道，按源规则实时抓取",
            padding = PaddingValues(bottom = AuroraSpacing.sm),
        )
        LazyVerticalGrid(
            // 窄屏单列、宽屏多列，避免固定两列在平板上过度拉伸
            columns = GridCells.Adaptive(minSize = 170.dp),
            verticalArrangement = Arrangement.spacedBy(AuroraSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.md),
            contentPadding = PaddingValues(bottom = AuroraSpacing.lg),
        ) {
            item { ChannelEntry("小说频道", "书源解析 · 追更阅读", AuroraPrimary) { onNavigate("novel/store") } }
            item { ChannelEntry("漫画频道", "图源解析 · 画廊阅读", AuroraTertiary) { onNavigate("comic/store") } }
            item { ChannelEntry("视频频道", "片源解析 · 在线播放", AuroraSecondary) { onNavigate("video/list") } }
            item { ChannelEntry("直播频道", "弹幕互动 · 礼物狂欢", AuroraWarning) { onNavigate("live/list") } }
        }
    }
}

@Composable
private fun ChannelEntry(title: String, subtitle: String, color: Color, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(120.dp),
        shape = RoundedCornerShape(AuroraRadius.lg),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Box(Modifier.fillMaxSize().padding(AuroraSpacing.lg), contentAlignment = Alignment.CenterStart) {
            Column {
                Text(title, style = MaterialTheme.typography.titleLarge, color = color)
                androidx.compose.foundation.layout.Spacer(Modifier.height(AuroraSpacing.xs))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
