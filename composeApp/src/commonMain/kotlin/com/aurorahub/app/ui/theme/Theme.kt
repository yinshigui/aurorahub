package com.aurorahub.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ---------------------------------------------------------------------------
// 品牌色（保留原有常量名，外部调用无需改动）
// ---------------------------------------------------------------------------
val AuroraPrimary = Color(0xFF7C6BFF)
val AuroraSecondary = Color(0xFF22D3EE)
val AuroraTertiary = Color(0xFFFF7EB6)
val AuroraBackgroundDark = Color(0xFF0B0E14)
val AuroraSurfaceDark = Color(0xFF121722)
val AuroraSurfaceVariantDark = Color(0xFF1A2130)
val AuroraOutlineDark = Color(0xFF2A3345)
val AuroraTextDim = Color(0xFF9AA3B5)

// 语义色：直播角标、状态提示等跨页面统一使用
val AuroraLive = Color(0xFFE11D48)
val AuroraWarning = Color(0xFFF59E0B)
val AuroraSuccess = Color(0xFF4ADE80)

// ---------------------------------------------------------------------------
// 设计令牌：间距 / 圆角 / 动效
// 目的：替换散落在各页面的魔法数字，让组件节奏一致。
// ---------------------------------------------------------------------------
object AuroraSpacing {
    val xxs = 2.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val xxxl = 32.dp

    /** 页面左右安全边距 */
    val screen = 16.dp
    /** 卡片内部留白 */
    val card = 12.dp
    /** 横向内容流卡片间距 */
    val tileGap = 10.dp
    /** 分区之间的垂直呼吸区 */
    val section = 20.dp
}

object AuroraRadius {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val pill = 999.dp
}

object AuroraMotion {
    /** 可点击元素按下时的轻微缩放，提供即时物理反馈 */
    const val PressScale = 0.97f
    const val FeedbackDurationMs = 120
}

// ---------------------------------------------------------------------------
// 排版：明确字重与行高，建立标题 / 正文 / 元信息三级层次
// ---------------------------------------------------------------------------
private val headlineSmallStyle = TextStyle(
    fontWeight = FontWeight.SemiBold,
    fontSize = 24.sp,
    lineHeight = 32.sp,
)
private val titleLargeStyle = TextStyle(
    fontWeight = FontWeight.SemiBold,
    fontSize = 20.sp,
    lineHeight = 28.sp,
)
private val titleMediumStyle = TextStyle(
    fontWeight = FontWeight.SemiBold,
    fontSize = 16.sp,
    lineHeight = 24.sp,
)
private val titleSmallStyle = TextStyle(
    fontWeight = FontWeight.Medium,
    fontSize = 14.sp,
    lineHeight = 20.sp,
)
private val bodyLargeStyle = TextStyle(fontSize = 16.sp, lineHeight = 24.sp)
private val bodyMediumStyle = TextStyle(fontSize = 14.sp, lineHeight = 21.sp)
private val bodySmallStyle = TextStyle(fontSize = 12.sp, lineHeight = 18.sp)
private val labelLargeStyle = TextStyle(fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp)
private val labelMediumStyle = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp)
private val labelSmallStyle = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 16.sp)

val AuroraTypography = Typography(
    headlineSmall = headlineSmallStyle,
    titleLarge = titleLargeStyle,
    titleMedium = titleMediumStyle,
    titleSmall = titleSmallStyle,
    bodyLarge = bodyLargeStyle,
    bodyMedium = bodyMediumStyle,
    bodySmall = bodySmallStyle,
    labelLarge = labelLargeStyle,
    labelMedium = labelMediumStyle,
    labelSmall = labelSmallStyle,
)

/** 全局形状：Material 组件（Button/Card/Chip）自动继承统一圆角 */
val AuroraShapes = Shapes(
    extraSmall = RoundedCornerShape(AuroraRadius.xs),
    small = RoundedCornerShape(AuroraRadius.sm),
    medium = RoundedCornerShape(AuroraRadius.md),
    large = RoundedCornerShape(AuroraRadius.lg),
    extraLarge = RoundedCornerShape(28.dp),
)

// ---------------------------------------------------------------------------
// 配色：深色保留极光基调并补齐容器语义色；浅色补齐完整色阶
// ---------------------------------------------------------------------------
private val DarkColors = darkColorScheme(
    primary = AuroraPrimary,
    onPrimary = Color(0xFF12101F),
    primaryContainer = Color(0xFF2A2450),
    onPrimaryContainer = Color(0xFFDAD5FF),
    secondary = AuroraSecondary,
    onSecondary = Color(0xFF06212A),
    secondaryContainer = Color(0xFF123B45),
    onSecondaryContainer = Color(0xFFB8F2FF),
    tertiary = AuroraTertiary,
    onTertiary = Color(0xFF2A0E1D),
    tertiaryContainer = Color(0xFF49243A),
    onTertiaryContainer = Color(0xFFFFD3E6),
    background = AuroraBackgroundDark,
    onBackground = Color(0xFFE8EBF2),
    surface = AuroraSurfaceDark,
    onSurface = Color(0xFFE8EBF2),
    surfaceVariant = AuroraSurfaceVariantDark,
    onSurfaceVariant = Color(0xFFB8C0D0),
    surfaceDim = AuroraBackgroundDark,
    surfaceBright = Color(0xFF1A2130),
    surfaceContainerLowest = Color(0xFF080B10),
    surfaceContainerLow = AuroraSurfaceDark,
    surfaceContainer = AuroraSurfaceDark,
    surfaceContainerHigh = AuroraSurfaceVariantDark,
    surfaceContainerHighest = Color(0xFF222B3D),
    outline = AuroraOutlineDark,
    outlineVariant = Color(0xFF202839),
    error = Color(0xFFFF6B81),
    onError = Color(0xFF330A11),
    errorContainer = Color(0xFF48202A),
    onErrorContainer = Color(0xFFFFD3DA),
    scrim = Color(0xFF000000),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF5A4AE3),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE6E1FF),
    onPrimaryContainer = Color(0xFF1B1161),
    secondary = Color(0xFF0891B2),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCFF5FF),
    onSecondaryContainer = Color(0xFF083344),
    tertiary = Color(0xFFDB2777),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE0EE),
    onTertiaryContainer = Color(0xFF510E32),
    background = Color(0xFFFBFCFF),
    onBackground = Color(0xFF141A24),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF141A24),
    surfaceVariant = Color(0xFFF1F4FA),
    onSurfaceVariant = Color(0xFF4A5568),
    surfaceDim = Color(0xFFE9ECF3),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F9FD),
    surfaceContainer = Color(0xFFF1F4FA),
    surfaceContainerHigh = Color(0xFFE9ECF3),
    surfaceContainerHighest = Color(0xFFE1E6F0),
    outline = Color(0xFFC7D0DE),
    outlineVariant = Color(0xFFE1E6F0),
    error = Color(0xFFD62746),
    onError = Color.White,
    errorContainer = Color(0xFFFFE4E8),
    onErrorContainer = Color(0xFF5C0A1B),
    scrim = Color(0xFF000000),
)

@Composable
fun AuroraTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    SystemBarLaurels(
        statusBarColor = colorScheme.background,
        navigationBarColor = colorScheme.background,
        darkIcons = !darkTheme, // 浅色主题下用深色系统栏图标
    )
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AuroraTypography,
        shapes = AuroraShapes,
        content = content,
    )
}
