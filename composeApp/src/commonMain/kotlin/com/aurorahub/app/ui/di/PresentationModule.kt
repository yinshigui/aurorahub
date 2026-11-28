package com.aurorahub.app.ui.di

import com.aurorahub.app.ui.feature.comic.ComicDetailViewModel
import com.aurorahub.app.ui.feature.comic.ComicReaderViewModel
import com.aurorahub.app.ui.feature.comic.ComicStoreViewModel
import com.aurorahub.app.ui.feature.live.LiveListViewModel
import com.aurorahub.app.ui.feature.live.LiveRoomViewModel
import com.aurorahub.app.ui.feature.novel.NovelDetailViewModel
import com.aurorahub.app.ui.feature.novel.NovelReaderViewModel
import com.aurorahub.app.ui.feature.novel.NovelStoreViewModel
import com.aurorahub.app.ui.feature.video.VideoDetailViewModel
import com.aurorahub.app.ui.feature.video.VideoListViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/**
 * Presentation 层 Koin 模块（M3/R07）。
 *
 * 刻意不放入 core/di/AppModule.kt：架构铁律要求 core.* 不能依赖 ui.*，
 * ViewModel 属于 UI 层，因此单独成模块并在 App.kt 的 KoinApplication 中装配。
 * viewModel { } 每次由 koinViewModel() 从 ViewModelStore 获取/创建，配置变更后状态保持。
 */
val presentationModule = module {
    viewModel { NovelStoreViewModel(get(), get()) }
    viewModel { NovelDetailViewModel(get(), get()) }
    viewModel { NovelReaderViewModel(get(), get()) }

    viewModel { ComicStoreViewModel(get(), get()) }
    viewModel { ComicDetailViewModel(get(), get()) }
    viewModel { ComicReaderViewModel(get(), get()) }

    viewModel { VideoListViewModel(get(), get()) }
    viewModel { VideoDetailViewModel(get(), get()) }

    viewModel { LiveListViewModel(get(), get()) }
    viewModel { LiveRoomViewModel(get(), get()) }
}
