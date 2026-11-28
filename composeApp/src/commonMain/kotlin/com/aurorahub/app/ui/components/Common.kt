package com.aurorahub.app.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.aurorahub.app.ui.theme.AuroraMotion
import com.aurorahub.app.ui.theme.AuroraPrimary
import com.aurorahub.app.ui.theme.AuroraRadius
import com.aurorahub.app.ui.theme.AuroraSpacing

/**
 * 统一点击反馈：Material 涟漪 + 轻微按压缩放。
 * 所有列表卡片、文字按钮、可点击行都应走这里，避免各页面反馈不一致。
 */
@Composable
fun Modifier.auroraClickable(
    enabled: Boolean = true,
    onClick: () -> Unit,
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale = remember { Animatable(1f) }
    LaunchedEffect(pressed, enabled) {
        scale.animateTo(
            targetValue = if (pressed && enabled) AuroraMotion.PressScale else 1f,
            animationSpec = tween(AuroraMotion.FeedbackDurationMs),
        )
    }
    return this
        .graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        }
        .clickable(
            enabled = enabled,
            interactionSource = interactionSource,
            indication = ripple(),
            onClick = onClick,
        )
}

/** 封面图：AsyncImage + 主题渐变占位，统一圆角 */
@Composable
fun CoverImage(
    url: String,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    Box(modifier.clip(RoundedCornerShape(AuroraRadius.md))) {
        if (url.isNotBlank()) {
            AsyncImage(
                model = url,
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                            MaterialTheme.colorScheme.surfaceContainerLowest,
                        ),
                    ),
                ),
            )
        }
    }
}

@Composable
fun LoadingBox(message: String = "加载中…") {
    Column(
        Modifier.fillMaxSize().padding(AuroraSpacing.xxxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(color = AuroraPrimary)
        Spacer(Modifier.height(AuroraSpacing.md))
        Text(
            message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * 统一错误态（R06）。
 *
 * [compact] = true 时在列表页以横幅形式嵌入，不遮挡已有内容；
 * [demoData] = true 表示当前列表来自 BuiltinData 兜底，必须显示「演示数据」角标。
 * 原有两参数调用方式完全兼容。
 */
@Composable
fun ErrorBox(
    message: String = "加载失败，源不可达",
    onRetry: (() -> Unit)? = null,
    demoData: Boolean = false,
    compact: Boolean = false,
) {
    if (compact) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(AuroraRadius.md))
                .background(MaterialTheme.colorScheme.errorContainer)
                .padding(horizontal = AuroraSpacing.md, vertical = AuroraSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
        ) {
            Icon(
                if (demoData) Icons.Outlined.Info else Icons.Outlined.Warning,
                contentDescription = if (demoData) "演示数据" else "错误",
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(18.dp),
            )
            Text(
                message,
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                maxLines = 2,
            )
            onRetry?.let {
                Text(
                    "重试",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier
                        .auroraClickable(onClick = it)
                        .padding(horizontal = AuroraSpacing.xs),
                )
            }
        }
        return
    }

    Column(
        Modifier.fillMaxSize().padding(AuroraSpacing.xxxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .size(56.dp)
                .background(MaterialTheme.colorScheme.errorContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Outlined.Warning,
                contentDescription = "错误",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(32.dp),
            )
        }
        Spacer(Modifier.height(AuroraSpacing.md))
        if (demoData) {
            Text(
                "演示数据",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(AuroraSpacing.sm))
        }
        Text(
            message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        onRetry?.let {
            Spacer(Modifier.height(AuroraSpacing.lg))
            Button(onClick = it) { Text("重试") }
        }
    }
}

@Composable
fun SectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().padding(vertical = AuroraSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
    ) {
        Box(
            Modifier
                .size(width = AuroraSpacing.xxs, height = 20.dp)
                .background(AuroraPrimary, RoundedCornerShape(AuroraRadius.xs)),
        )
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.weight(1f))
        trailing?.invoke()
    }
}

/** 源/分类选择 chip 行：窄屏可横向滚动，避免挤压 */
@Composable
fun ChipRow(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .animateContentSize(),
        horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
    ) {
        items.forEachIndexed { i, label ->
            FilterChip(
                selected = i == selectedIndex,
                onClick = { onSelect(i) },
                label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            )
        }
    }
}

/** 列表卡片通用信息行 */
@Composable
fun MetaRow(meta: List<String>, modifier: Modifier = Modifier) {
    val items = meta.filter { it.isNotBlank() }
    if (items.isEmpty()) return
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AuroraSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEach {
            Text(
                it,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 页面标题：标题与副标题之间保留固定节奏 */
@Composable
fun ScreenHeader(
    title: String,
    subtitle: String? = null,
    padding: PaddingValues = PaddingValues(0.dp),
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(padding)
            .padding(bottom = AuroraSpacing.xs),
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        if (subtitle != null) {
            Spacer(Modifier.height(AuroraSpacing.xs))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 全局 Snackbar 队列：App 根部提供，任意屏幕经 LocalAuroraSnackbar 发起操作反馈 */
val LocalAuroraSnackbar = staticCompositionLocalOf<SnackbarHostState?> { null }

/** M3 顶栏：返回箭头 + 标题 + 动作区，详情/子页统一入口。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuroraTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                }
            }
        },
        actions = { actions?.invoke(this) },
        // 外层 Scaffold 已消费 WindowInsets.systemBars，这里不再叠加
        windowInsets = WindowInsets(0),
    )
}
