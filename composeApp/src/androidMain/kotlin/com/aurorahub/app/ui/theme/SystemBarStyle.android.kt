package com.aurorahub.app.ui.theme

import android.app.Activity
import android.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Android 端 actual：通过 WindowInsetsControllerCompat 设置系统栏颜色与图标明暗。
 *
 * enableEdgeToEdge() 已在 MainActivity.onCreate 调用（Activity 1.8+ 提供），
 * 这里只负责同步颜色和外观，不再重复调用。
 */
@Composable
actual fun SystemBarLaurels(
    statusBarColor: androidx.compose.ui.graphics.Color,
    navigationBarColor: androidx.compose.ui.graphics.Color,
    darkIcons: Boolean,
) {
    val context = LocalContext.current
    LaunchedEffect(statusBarColor, navigationBarColor, darkIcons) {
        val activity = context as? Activity ?: return@LaunchedEffect
        val window = activity.window ?: return@LaunchedEffect
        val controller = WindowInsetsControllerCompat(window, window.decorView)

        // 颜色
        @Suppress("DEPRECATION")
        window.statusBarColor = statusBarColor.toAndroid()
        @Suppress("DEPRECATION")
        window.navigationBarColor = navigationBarColor.toAndroid()

        // 图标明暗：darkIcons=true → 深色图标（浅色系统栏背景），否则浅色图标
        controller.isAppearanceLightStatusBars = darkIcons
        controller.isAppearanceLightNavigationBars = darkIcons
    }
}

private fun androidx.compose.ui.graphics.Color.toAndroid(): Int =
    Color.argb(
        (alpha * 255).toInt().coerceIn(0, 255),
        (red * 255).toInt().coerceIn(0, 255),
        (green * 255).toInt().coerceIn(0, 255),
        (blue * 255).toInt().coerceIn(0, 255),
    )
