package com.aurorahub.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// 极光主题色
val AuroraPrimary = Color(0xFF7C6BFF)
val AuroraSecondary = Color(0xFF22D3EE)
val AuroraTertiary = Color(0xFFFF7EB6)
val AuroraBackgroundDark = Color(0xFF0B0E14)
val AuroraSurfaceDark = Color(0xFF121722)
val AuroraSurfaceVariantDark = Color(0xFF1A2130)
val AuroraOutlineDark = Color(0xFF2A3345)
val AuroraTextDim = Color(0xFF9AA3B5)

private val DarkColors = darkColorScheme(
    primary = AuroraPrimary,
    onPrimary = Color.White,
    secondary = AuroraSecondary,
    onSecondary = Color.Black,
    tertiary = AuroraTertiary,
    background = AuroraBackgroundDark,
    onBackground = Color(0xFFE8EBF2),
    surface = AuroraSurfaceDark,
    onSurface = Color(0xFFE8EBF2),
    surfaceVariant = AuroraSurfaceVariantDark,
    onSurfaceVariant = Color(0xFFB8C0D0),
    outline = AuroraOutlineDark,
    surfaceContainer = AuroraSurfaceDark,
    surfaceContainerHigh = AuroraSurfaceVariantDark,
    surfaceContainerHighest = Color(0xFF222B3D),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF5A4AE3),
    secondary = Color(0xFF0891B2),
    tertiary = Color(0xFFDB2777),
)

val AuroraTypography = Typography()

@Composable
fun AuroraTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AuroraTypography,
        content = content,
    )
}
