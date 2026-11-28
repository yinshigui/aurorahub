package com.aurorahub.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.aurorahub.app.core.di.appModule
import com.aurorahub.app.core.perf.StartupTimer
import com.aurorahub.app.ui.feature.comic.ComicDetailScreen
import com.aurorahub.app.ui.feature.comic.ComicReaderScreen
import com.aurorahub.app.ui.feature.comic.ComicStoreScreen
import com.aurorahub.app.ui.feature.discover.DiscoverScreen
import com.aurorahub.app.ui.feature.home.HomeScreen
import com.aurorahub.app.ui.feature.live.LiveListScreen
import com.aurorahub.app.ui.feature.live.LiveRoomScreen
import com.aurorahub.app.ui.feature.mine.BookshelfScreen
import com.aurorahub.app.ui.feature.mine.FavoritesScreen
import com.aurorahub.app.ui.feature.mine.HistoryScreen
import com.aurorahub.app.ui.feature.mine.MineScreen
import com.aurorahub.app.ui.feature.mine.SettingsScreen
import com.aurorahub.app.ui.feature.mine.SourceManagerScreen
import com.aurorahub.app.ui.feature.novel.NovelDetailScreen
import com.aurorahub.app.ui.feature.novel.NovelReaderScreen
import com.aurorahub.app.ui.feature.novel.NovelStoreScreen
import com.aurorahub.app.ui.feature.video.VideoDetailScreen
import com.aurorahub.app.ui.feature.video.VideoListScreen
import com.aurorahub.app.ui.navigation.ComicDetailArgs
import com.aurorahub.app.ui.navigation.ComicReaderArgs
import com.aurorahub.app.ui.navigation.LiveRoomArgs
import com.aurorahub.app.ui.navigation.NovelDetailArgs
import com.aurorahub.app.ui.navigation.NovelReaderArgs
import com.aurorahub.app.ui.navigation.Routes
import com.aurorahub.app.ui.navigation.VideoDetailArgs
import com.aurorahub.app.ui.di.presentationModule
import com.aurorahub.app.ui.components.LocalAuroraSnackbar
import com.aurorahub.app.ui.theme.AuroraTheme
import org.koin.compose.KoinApplication

/** 非 Android 端没有 Activity 作为 ViewModelStoreOwner，提供一个应用级兜底 owner。 */
private class FallbackViewModelStoreOwner : ViewModelStoreOwner {
    override val viewModelStore: ViewModelStore = ViewModelStore()
}

@Composable
fun App() {
    // M4/R13：只做打点，不改变生产逻辑；Release 下 Log 自动收敛 INFO
    StartupTimer.markAppStart()
    val fallbackOwner = remember { FallbackViewModelStoreOwner() }
    val owner = LocalViewModelStoreOwner.current ?: fallbackOwner
    KoinApplication(application = {
        modules(appModule, presentationModule)
    }) {
        val snackbarHostState = remember { SnackbarHostState() }
        CompositionLocalProvider(
            LocalViewModelStoreOwner provides owner,
            LocalAuroraSnackbar provides snackbarHostState,
        ) {
        AuroraTheme {
            val navController = rememberNavController()
            val backStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = backStackEntry?.destination?.route

            // 首帧打点：组合完成且 NavHost 已挂载，可比纯 Activity onCreate 更贴近用户感知
            LaunchedEffect(Unit) { StartupTimer.markFirstFrame() }

            // 统一导航入口：字符串路由自动解析为类型安全参数
            val onNavigate: (String) -> Unit = { route ->
                val args = Routes.parseRoute(route)
                if (args == null) navController.navigate(route) else navController.navigate(args)
            }

            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                // 外层 Scaffold 统一消费 WindowInsets.systemBars：
                // Tab 主页面/子页列表：直接拿到正确 padding
                // 全屏子页面：内层 Scaffold 需设 contentWindowInsets = WindowInsets(0) 避免叠加
                bottomBar = {
                    val inTopTabs = Routes.topTabs.any { it.route == currentRoute }
                    if (inTopTabs) {
                        NavigationBar {
                            Routes.topTabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(tab.route) {
                                            popUpTo(Routes.HOME) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        val (filled, outlined) = when (tab.route) {
                                            Routes.HOME -> Icons.Filled.Home to Icons.Outlined.Home
                                            Routes.DISCOVER -> Icons.Filled.Search to Icons.Outlined.Search
                                            else -> Icons.Filled.Person to Icons.Outlined.Person
                                        }
                                        Icon(
                                            if (selected) filled else outlined,
                                            contentDescription = tab.label,
                                        )
                                    },
                                    label = { Text(tab.label) },
                                )
                            }
                        }
                    }
                },
            ) { padding ->
                // 响应式：窄屏铺满；宽屏（桌面/Web）适当放宽内容并居中，保持阅读舒适度
                BoxWithConstraints(
                    Modifier.fillMaxSize().padding(padding),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    val contentMaxWidth = if (maxWidth > 1200.dp) 1120.dp else 960.dp
                    NavHost(
                        navController = navController,
                        startDestination = Routes.HOME,
                        modifier = Modifier.fillMaxSize().widthIn(max = contentMaxWidth),
                    ) {
                    // 三主 Tab
                    composable(Routes.HOME) { HomeScreen(onNavigate) }
                    composable(Routes.DISCOVER) { DiscoverScreen(onNavigate) }
                    composable(Routes.MINE) { MineScreen(onNavigate) }

                    // 小说
                    composable(Routes.NOVEL_STORE) { NovelStoreScreen(onNavigate) }
                    composable<NovelDetailArgs> { entry ->
                        val args = entry.toRoute<NovelDetailArgs>()
                        NovelDetailScreen(args.sourceId, args.bookId, onBack = { navController.popBackStack() }, onNavigate = onNavigate)
                    }
                    composable<NovelReaderArgs> { entry ->
                        val args = entry.toRoute<NovelReaderArgs>()
                        NovelReaderScreen(args.sourceId, args.bookId, args.chapterIndex, onBack = { navController.popBackStack() })
                    }

                    // 漫画
                    composable(Routes.COMIC_STORE) { ComicStoreScreen(onNavigate) }
                    composable<ComicDetailArgs> { entry ->
                        val args = entry.toRoute<ComicDetailArgs>()
                        ComicDetailScreen(args.sourceId, args.comicId, onBack = { navController.popBackStack() }, onNavigate = onNavigate)
                    }
                    composable<ComicReaderArgs> { entry ->
                        val args = entry.toRoute<ComicReaderArgs>()
                        ComicReaderScreen(args.sourceId, args.comicId, args.chapterIndex, onBack = { navController.popBackStack() })
                    }

                    // 视频
                    composable(Routes.VIDEO_LIST) { VideoListScreen(onNavigate) }
                    composable<VideoDetailArgs> { entry ->
                        val args = entry.toRoute<VideoDetailArgs>()
                        VideoDetailScreen(args.sourceId, args.videoId, onBack = { navController.popBackStack() }, onNavigate = onNavigate)
                    }

                    // 直播
                    composable(Routes.LIVE_LIST) { LiveListScreen(onNavigate) }
                    composable<LiveRoomArgs> { entry ->
                        val args = entry.toRoute<LiveRoomArgs>()
                        LiveRoomScreen(args.sourceId, args.roomId, onBack = { navController.popBackStack() })
                    }

                    // 我的子页
                    composable(Routes.SHELF) { BookshelfScreen(onBack = { navController.popBackStack() }, onNavigate = onNavigate) }
                    composable(Routes.HISTORY) { HistoryScreen(onBack = { navController.popBackStack() }, onNavigate = onNavigate) }
                    composable(Routes.FAVORITES) { FavoritesScreen(onBack = { navController.popBackStack() }, onNavigate = onNavigate) }
                    composable(Routes.SOURCES) { SourceManagerScreen(onBack = { navController.popBackStack() }) }
                    composable(Routes.SETTINGS) { SettingsScreen(onBack = { navController.popBackStack() }) }
                    }
                }
            }
        }
        }
    }
}
