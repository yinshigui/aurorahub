package com.aurorahub.app

import com.aurorahub.app.core.data.BuiltinData
import com.aurorahub.app.core.data.ComicsRepository
import com.aurorahub.app.core.data.LivesRepository
import com.aurorahub.app.core.data.ResultState
import com.aurorahub.app.core.data.VideosRepository
import com.aurorahub.app.core.data.valueOr
import com.aurorahub.app.core.data.model.ComicChapter
import com.aurorahub.app.core.network.Http
import com.aurorahub.app.core.source.BuiltinSources
import com.aurorahub.app.core.source.SourceManager
import com.aurorahub.app.core.source.model.ComicSource
import com.aurorahub.app.core.source.model.ContentSource
import com.aurorahub.app.core.source.model.LiveSource
import com.aurorahub.app.core.source.model.VideoSource
import com.aurorahub.app.core.source.rule.RuleEngine
import com.aurorahub.app.core.store.LocalStore
import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock

/**
 * M4/R12：补齐漫画/视频/直播仓储的兜底与解析路径，提升核心层覆盖率。
 * 使用 `data:` 伪协议与 BuiltinData，零网络依赖；LocalStore 使用跨端内存替身。
 */
class RepositoryChannelTest {

    private fun sources(channel: ContentSource): SourceManager {
        val unique = "${Clock.System.now().toEpochMilliseconds()}-${Random.nextInt(100_000)}"
        val store = LocalStore(TestMemoryFileSystem(), "build/test-fixtures/channel-$unique")
        BuiltinSources.all.forEach { store.setSourceEnabled(it.id, false) }
        store.addCustomSource(channel)
        return SourceManager(store)
    }

    @Test
    fun `漫画仓储兜底路径返回演示数据且标记为Fallback`() = runTest {
        val src = ContentSource(id = "comic_empty", name = "空漫画源", baseUrl = "https://example.test", comic = ComicSource())
        val repo = ComicsRepository(Http(), RuleEngine(Http()), sources(src))

        val list = repo.exploreResult(src.id, 0)
        assertTrue(list is ResultState.Fallback)
        assertEquals(BuiltinData.comics, list.data)

        val builtin = BuiltinData.comics.first()
        val detail = repo.detailResult(src.id, builtin.id)
        assertTrue(detail is ResultState.Fallback)
        assertEquals(builtin.name, detail.data.name)

        val chapters: ResultState<List<ComicChapter>> = repo.chaptersResult(src.id, builtin)
        assertTrue(chapters is ResultState.Success, "无章节规则时视为单章模式，不是失败态")
        assertEquals(1, chapters.data.size)

        val pages = repo.pagesResult(src.id, builtin, chapters.data.first())
        assertTrue(pages is ResultState.Fallback)
        assertEquals(12, pages.data.size)
    }

    @Test
    fun `直播仓储兜底路径返回演示直播间`() = runTest {
        val src = ContentSource(id = "live_empty", name = "空直播源", baseUrl = "https://example.test", live = LiveSource())
        val repo = LivesRepository(Http(), RuleEngine(Http()), sources(src))

        val list = repo.exploreResult(src.id, 0)
        assertTrue(list is ResultState.Fallback)
        assertEquals(BuiltinData.liveRooms, list.data)

        val builtin = BuiltinData.liveRooms.first()
        val room = repo.roomResult(src.id, builtin.id)
        assertTrue(room is ResultState.Fallback)
        assertEquals(builtin.name, room.data.name)
    }

    @Test
    fun `旧签名与搜索兜底路径行为不变`() = runTest {
        val src = ContentSource(id = "comic_legacy", name = "空漫画源", baseUrl = "https://example.test", comic = ComicSource())
        val repo = ComicsRepository(Http(), RuleEngine(Http()), sources(src))

        assertTrue(repo.explore(src.id, 0).isNotEmpty(), "旧签名仍应返回 BuiltinData")
        assertTrue(repo.search(src.id, "星").isNotEmpty())
        assertTrue(repo.searchResult(src.id, "完全不存在的关键词").valueOr(emptyList()).isNotEmpty())
        repo.clearCache()
    }

    @Test
    fun `视频仓储兜底详情不抛异常`() = runTest {
        val src = ContentSource(id = "video_empty", name = "空视频源", baseUrl = "https://example.test", video = VideoSource())
        val repo = VideosRepository(Http(), RuleEngine(Http()), sources(src))

        val detail = repo.detailResult(src.id, BuiltinData.videos.first().id)
        assertTrue(detail is ResultState.Fallback)
        assertTrue(detail.data.playUrl.isNotBlank())
    }
}
