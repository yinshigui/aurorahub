package com.aurorahub.app

import com.aurorahub.app.core.data.NovelRepository
import com.aurorahub.app.core.data.VideosRepository
import com.aurorahub.app.core.network.Http
import com.aurorahub.app.core.source.BuiltinSources
import com.aurorahub.app.core.source.SourceManager
import com.aurorahub.app.core.source.model.ContentSource
import com.aurorahub.app.core.source.model.ExploreGroup
import com.aurorahub.app.core.source.model.NovelSource
import com.aurorahub.app.core.source.model.RuleSet
import com.aurorahub.app.core.source.model.VideoSource
import com.aurorahub.app.core.source.rule.RuleEngine
import com.aurorahub.app.core.store.LocalStore
import com.aurorahub.app.ui.feature.common.UiState
import com.aurorahub.app.ui.feature.common.dataOrNull
import com.aurorahub.app.ui.feature.common.usingFallback
import com.aurorahub.app.ui.feature.novel.NovelStoreViewModel
import com.aurorahub.app.ui.feature.video.VideoDetailViewModel
import com.aurorahub.app.ui.feature.video.VideoListViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * M3/R07：ViewModel 独立单测。
 *
 * 使用 data: 伪协议源，零网络依赖；TestScope 注入 ViewModel，runTest 驱动所有协程。
 * 覆盖：UiState 成功态、分组切换、追加分组分页、配置变更后状态保持、收藏状态与错误态。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelStateTest {

    private fun testStore(name: String): LocalStore {
        val unique = "${Clock.System.now().toEpochMilliseconds()}-${Random.nextInt(100_000)}"
        val store = LocalStore(TestMemoryFileSystem(), "build/test-fixtures/$name-$unique")
        // 关闭内置演示源，保证测试只走 data: 规则源
        BuiltinSources.all.forEach { store.setSourceEnabled(it.id, false) }
        return store
    }

    private val listRules = RuleSet(
        list = "$.items[*]",
        name = "$.name",
        detailUrl = "https://example.test/item",
        cover = "$.cover",
    )

    private fun novelSource(): ContentSource = ContentSource(
        id = "custom_test_novel",
        name = "测试小说源",
        baseUrl = "https://example.test",
        novel = NovelSource(
            explores = listOf(
                ExploreGroup(
                    "第一组",
                    dataUrl("""{"items":[{"id":"n1","name":"小说一","cover":""}]}"""),
                    listRules.copy(detailUrl = "https://example.test/n1"),
                ),
                ExploreGroup(
                    "第二组",
                    dataUrl("""{"items":[{"id":"n2","name":"小说二","cover":""}]}"""),
                    listRules.copy(detailUrl = "https://example.test/n2"),
                ),
            ),
        ),
    )

    private fun videoSource(): ContentSource = ContentSource(
        id = "custom_test_video",
        name = "测试视频源",
        baseUrl = "https://example.test",
        video = VideoSource(
            explores = listOf(
                ExploreGroup("影片一", dataUrl("""{"items":[{"id":"v1","name":"视频一","cover":"","url":"https://example.test/1.mp4"}]}"""), listRules),
                ExploreGroup("影片二", dataUrl("""{"items":[{"id":"v2","name":"视频二","cover":"","url":"https://example.test/2.mp4"}]}"""), listRules),
            ),
        ),
    )

    private fun dataUrl(json: String): String = Http.DATA_PREFIX + json

    @Test
    fun `小说书城 ViewModel 加载成功 追加分组分页且旋转后保持状态`() = runTest {
        val store = testStore("novel-vm")
        store.addCustomSource(novelSource())
        val sources = SourceManager(store)
        val repo = NovelRepository(Http(), RuleEngine(Http()), sources)
        val vm = NovelStoreViewModel(repo, sources, this)

        vm.ensureLoaded()
        advanceUntilIdle()
        val first = vm.viewState.value
        assertTrue(first.state is UiState.Success, "首屏应为成功态，实际=$first")
        assertEquals(1, first.state.dataOrNull()!!.size)
        assertEquals("小说一", first.state.dataOrNull()!!.first().name)
        assertTrue(first.hasMore, "还有后续分组时应能加载更多")

        vm.loadMore()
        advanceUntilIdle()
        val second = vm.viewState.value
        assertEquals(2, second.state.dataOrNull()!!.size, "触底后应追加后续分组")
        assertFalse(second.hasMore, "所有分组加载完后不应再提示有更多")

        // 模拟配置变更：同一个 ViewModel 被重新订阅，不应重新抓取或重置状态
        vm.ensureLoaded()
        assertEquals(second, vm.viewState.value)
        vm.dispose()
    }

    @Test
    fun `视频列表 ViewModel 切换分类后刷新列表`() = runTest {
        val store = testStore("video-vm")
        store.addCustomSource(videoSource())
        val sources = SourceManager(store)
        val repo = VideosRepository(Http(), RuleEngine(Http()), sources)
        val vm = VideoListViewModel(repo, sources, this)

        vm.ensureLoaded()
        advanceUntilIdle()
        assertEquals("视频一", vm.state.value.dataOrNull()!!.first().name)
        assertEquals(0, vm.groupIndex.value)

        vm.selectGroup(1)
        advanceUntilIdle()
        assertEquals(1, vm.groupIndex.value)
        assertEquals("视频二", vm.state.value.dataOrNull()!!.first().name)
        assertTrue(vm.state.value is UiState.Success)
        vm.dispose()
    }

    @Test
    fun `视频详情 ViewModel 收藏状态与 LocalStore 双向同步`() = runTest {
        val store = testStore("video-detail-vm")
        store.addCustomSource(videoSource())
        val sources = SourceManager(store)
        val repo = VideosRepository(Http(), RuleEngine(Http()), sources)
        val vm = VideoDetailViewModel(repo, store, this)
        // WhileSubscribed 策略：测试中保持订阅，才能观察 StateFlow 更新
        val favoriteStates = mutableListOf<Boolean>()
        val collector = launch { vm.favorite.collect { favoriteStates += it } }
        advanceUntilIdle()

        // detailUrl 为绝对地址，仓储会按该 ID 命中缓存，避免详情页走兜底
        val videoId = "https://example.test/item"
        vm.ensureLoaded("custom_test_video", videoId)
        advanceUntilIdle()
        assertTrue(vm.state.value is UiState.Success)
        assertFalse(vm.state.value.usingFallback)
        assertFalse(vm.favorite.value)
        vm.toggleFavorite()
        advanceUntilIdle()
        assertTrue(
            vm.favorite.value,
            "收藏状态未同步：id=$videoId, favorites=${store.favorites.value.map { it.id }}, state=${vm.state.value}",
        )
        assertTrue(store.favorites.value.any { it.id == videoId })
        vm.toggleFavorite()
        advanceUntilIdle()
        assertFalse(vm.favorite.value)
        assertTrue(favoriteStates.contains(true), "应观察到收藏状态从 false 变为 true")
        collector.cancel()
        vm.dispose()
    }

    @Test
    fun `无可用内容源时 ViewModel 暴露错误态而非空白`() = runTest {
        val store = testStore("empty-vm")
        val sources = SourceManager(store)
        val repo = VideosRepository(Http(), RuleEngine(Http()), sources)
        val vm = VideoListViewModel(repo, sources, this)

        vm.ensureLoaded()
        advanceUntilIdle()
        assertTrue(vm.state.value is UiState.Error)
        vm.dispose()
    }
}
