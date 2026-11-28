package com.aurorahub.app

import com.aurorahub.app.core.data.BuiltinData
import com.aurorahub.app.core.data.NovelRepository
import com.aurorahub.app.core.network.Http
import com.aurorahub.app.core.source.BuiltinSources
import com.aurorahub.app.core.source.SourceManager
import com.aurorahub.app.core.source.model.ContentSource
import com.aurorahub.app.core.source.model.NovelSource
import com.aurorahub.app.core.source.rule.RuleEngine
import com.aurorahub.app.core.store.LocalStore
import com.aurorahub.app.ui.feature.common.UiState
import com.aurorahub.app.ui.feature.common.dataOrNull
import com.aurorahub.app.ui.feature.novel.NovelDetailViewModel
import com.aurorahub.app.ui.feature.novel.NovelReaderViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Clock

/**
 * M4/R12：关键流程集成测试「详情 → 阅读 → 进度 → 重建实例后进度保持」。
 *
 * 使用 `data:` 无关的 BuiltinData 兜底路径（演示源缺规则时仓储会返回带 Fallback 标识的数据），
 * 避免真实网络；LocalStore 使用 commonTest 的内存 FS，重建实例模拟进程重启。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ReadingFlowIntegrationTest {

    private companion object {
        const val SOURCE_ID = "integration_novel_source"
    }

    @Test
    fun `详情到阅读再重建ViewModel后进度保持`() = runTest {
        val unique = "${Clock.System.now().toEpochMilliseconds()}-${Random.nextInt(100_000)}"
        val dir = "build/test-fixtures/reading-flow-$unique"
        val fs = TestMemoryFileSystem()
        val store = LocalStore(fs, dir)
        BuiltinSources.all.forEach { store.setSourceEnabled(it.id, false) }
        store.addCustomSource(
            ContentSource(
                id = SOURCE_ID,
                name = "集成测试小说源",
                baseUrl = "https://example.test",
                novel = NovelSource(),
            ),
        )

        val sources = SourceManager(store)
        val repo = NovelRepository(Http(), RuleEngine(Http()), sources)
        val bookId = BuiltinData.novels.first().id

        // 1) 详情：无规则时走 BuiltinData 兜底，UI 仍拿到可阅读的书籍与目录
        val detailVm = NovelDetailViewModel(repo, store, this)
        detailVm.ensureLoaded(SOURCE_ID, bookId)
        advanceUntilIdle()
        val detail = detailVm.uiState.value.dataOrNull()
        assertNotNull(detail, "详情应返回可展示的数据")
        assertEquals(bookId, detail.book.id)
        assertTrue(detail.toc.isNotEmpty(), "目录不应为空")
        assertTrue(store.history.value.any { it.id == bookId }, "进入详情应写入历史")

        // 2) 阅读：切到第 2 章，阅读器写入进度
        val readerVm = NovelReaderViewModel(repo, store, this)
        readerVm.ensureLoaded(SOURCE_ID, bookId, 2)
        advanceUntilIdle()
        val readerState = readerVm.viewState.value.state
        assertTrue(readerState is UiState.Success, "阅读页应加载成功，实际=$readerState")
        assertEquals(2, readerState.dataOrNull()?.chapterIndex)
        assertEquals(2, store.getProgress("novel:$SOURCE_ID:$bookId"))

        // 3) 模拟进程重启：同一个 FS 重建 store 与 ViewModel，进度应保留
        val restartedStore = LocalStore(fs, dir)
        assertEquals(2, restartedStore.getProgress("novel:$SOURCE_ID:$bookId"), "重建后进度不应丢失")
        val restartedSources = SourceManager(restartedStore)
        val restartedRepo = NovelRepository(Http(), RuleEngine(Http()), restartedSources)
        val restartedVm = NovelDetailViewModel(restartedRepo, restartedStore, this)
        assertEquals(2, restartedVm.readingChapter(SOURCE_ID, bookId))
        assertTrue(restartedStore.history.value.any { it.id == bookId })

        detailVm.dispose()
        readerVm.dispose()
        restartedVm.dispose()
    }
}
