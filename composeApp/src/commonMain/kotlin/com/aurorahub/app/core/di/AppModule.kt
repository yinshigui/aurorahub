package com.aurorahub.app.core.di

import com.aurorahub.app.core.data.ComicsRepository
import com.aurorahub.app.core.data.LivesRepository
import com.aurorahub.app.core.data.NovelRepository
import com.aurorahub.app.core.data.VideosRepository
import com.aurorahub.app.core.network.Http
import com.aurorahub.app.core.platform.appDataDir
import com.aurorahub.app.core.platform.appFileSystem
import com.aurorahub.app.core.source.SourceManager
import com.aurorahub.app.core.source.rule.RuleEngine
import com.aurorahub.app.core.store.LocalStore
import org.koin.dsl.module

/** 应用级 Koin 模块：网络 / 规则引擎 / 本地存储 / 源管理 / 四频道仓储 */
val appModule = module {
    single { Http() }
    single { RuleEngine(get()) }
    single { LocalStore(appFileSystem(), appDataDir()) }
    single { SourceManager(get()) }
    single { NovelRepository(get(), get(), get()) }
    single { ComicsRepository(get(), get(), get()) }
    single { VideosRepository(get(), get(), get()) }
    single { LivesRepository(get(), get(), get()) }
}
