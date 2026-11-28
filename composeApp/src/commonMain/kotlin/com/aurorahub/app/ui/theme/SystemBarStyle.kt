package com.aurorahub.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * 系统栏（状态栏 / 导航栏）样式控制器。
 *
 * Android 端通过 WindowInsetsControllerCompat 动态设置状态栏/导航栏颜色与图标明暗；
 * Desktop / Wasm / iOS 暂无系统栏概念，actual 为空实现。
 */
@Composable
expect fun SystemBarLaurels(
    statusBarColor: Color,
    navigationBarColor: Color,
    darkIcons: Boolean,
)
