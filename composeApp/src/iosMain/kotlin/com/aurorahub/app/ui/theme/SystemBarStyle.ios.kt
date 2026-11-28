package com.aurorahub.app.ui.theme

import androidx.compose.runtime.Composable

/** iOS 端暂用空实现（UIKit 原生系统栏不在 Compose 控制范围）。 */
@Composable
actual fun SystemBarLaurels(
    statusBarColor: androidx.compose.ui.graphics.Color,
    navigationBarColor: androidx.compose.ui.graphics.Color,
    darkIcons: Boolean,
) = Unit
