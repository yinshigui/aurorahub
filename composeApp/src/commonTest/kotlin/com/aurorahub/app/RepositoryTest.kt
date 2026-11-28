package com.aurorahub.app

import com.aurorahub.app.core.data.BaseRepository
import com.aurorahub.app.core.data.CachePolicy
import com.aurorahub.app.core.data.DataFailure
import com.aurorahub.app.core.data.ResultState
import com.aurorahub.app.core.data.TtlCache
import com.aurorahub.app.core.data.userMessage
import com.aurorahub.app.core.network.Http
import com.aurorahub.app.core.source.model.ContentSource
import com.aurorahub.app.core.source.model.ExploreGroup
import com.aurorahub.app.core.source.model.RuleSet
import com.aurorahub.app.core.source.model.SearchRules
import com.aurorahub.app.core.source.rule.RuleEngine
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

/**
 * R04 缓存与仓储骨架测试（commonTest，JVM + WasmJs 均可编译执行）。
 *
 * 用一个最小 [BaseRepository] 子类验证：命中、TTL 失效、容量/LRU 淘汰、
 * 源缺失与解析异常时的 BuiltinData 兜底，以及双轨 `xxxResult()` 的错误语义。
 */
class RepositoryTest {

    private companion object {
        const val SOURCE_ID = "test_source"
        const val DATA_URL = "data:application/json,{}"
    }

    /** 只实现频道差异的最小仓储；parseItems 可通过 failParse 注入异常。 */
    private class TestRepository(
        engine: RuleEngine,
        lookup: (String) -> ContentSource?,
        cache: TtlCache<List<String>>,
        var failParse: Boolean = false,
    ) : BaseRepository<String>(engine, lookup, cache) {

        override val channel: String = "测试"

        override fun fallbackList(): List<String> = listOf("演示条目")

        override fun itemId(item: String): String = item

        override fun exploreGroups(src: ContentSource): List<ExploreGroup> =
            listOf(ExploreGroup("默认", DATA_URL, RuleSet(list = "x")))

        override fun searchRules(src: ContentSource): SearchRules = SearchRules(DATA_URL, RuleSet(list = "x"))

        override suspend fun parseItems(ctx: RuleEngine.Ctx, rules: RuleSet, sourceId: String): List<String> {
            if (failParse) error("模拟解析异常")
            return listOf("真实条目")
        }
    }

    private fun testSource(): ContentSource = ContentSource(
        id = SOURCE_ID,
        name = "测试源",
        baseUrl = "https://example.test",
    )

    private fun newRepo(
        source: ContentSource? = testSource(),
        cache: TtlCache<List<String>> = TtlCache(),
        failParse: Boolean = false,
    ): TestRepository = TestRepository(
        engine = RuleEngine(Http()),
        lookup = { id -> source?.takeIf { it.id == id } },
        cache = cache,
        failParse = failParse,
    )

    @Test
    fun `缓存参数默认值符合PRD Q7`() = runTest {
        assertEquals(200, CachePolicy.DEFAULT_MAX_ENTRIES)
        assertEquals(300_000L, CachePolicy.DEFAULT_TTL.inWholeMilliseconds)
        val cache = TtlCache<String>()
        cache.put("k", "v")
        assertEquals("v", cache.get("k"))
    }

    @Test
    fun `缓存命中优先于再次抓取`() = runTest {
        val cache = TtlCache<List<String>>()
        val repo = newRepo(cache = cache)

        assertEquals(ResultState.Success(listOf("真实条目")), repo.exploreResult(SOURCE_ID, 0))
        assertEquals(1, cache.size())

        // 直接改写缓存：第二次读取若返回改写值，证明确实命中缓存而非重新抓取
        cache.put("$SOURCE_ID:explore0", listOf("来自缓存"))
        assertEquals(listOf("来自缓存"), repo.explore(SOURCE_ID, 0))
    }

    @Test
    fun `TTL过期后缓存失效`() = runTest {
        var currentMillis = 1_000L
        val cache = TtlCache<String>(ttl = 60.milliseconds, nowMillisProvider = { currentMillis })
        cache.put("k", "旧值")
        assertEquals("旧值", cache.get("k"))
        currentMillis += 120L
        assertNull(cache.get("k"))
        assertEquals(0, cache.size())
    }

    @Test
    fun `容量超限按LRU淘汰`() = runTest {
        val cache = TtlCache<String>(maxEntries = 3)
        listOf("a", "b", "c", "d", "e").forEach { cache.put(it, it) }

        val retained = cache.snapshot()
        assertEquals(3, retained.size)
        assertTrue("e" in retained)
        assertFalse("a" in retained, "最早写入的条目应被淘汰")
        assertFalse("b" in retained, "次早写入的条目应被淘汰")

        // 命中刷新：b 被淘汰后重新写入 a,b，读取 a 再写 c，此时 b 应成为最旧条目
        val lru = TtlCache<String>(maxEntries = 2)
        lru.put("a", "a")
        lru.put("b", "b")
        assertEquals("a", lru.get("a"))
        lru.put("c", "c")
        assertEquals(setOf("a", "c"), lru.snapshot().toSet())
    }

    @Test
    fun `源不存在走兜底且结果为Fallback`() = runTest {
        val repo = newRepo(source = null)
        val result = repo.exploreResult(SOURCE_ID, 0)

        val fallback = result as? ResultState.Fallback
        assertTrue(fallback != null, "源不存在时应返回 Fallback")
        assertEquals(listOf("演示条目"), fallback.data)
        assertTrue(fallback.failure.kind == DataFailure.Kind.UNKNOWN)
        assertTrue(result.userMessage().contains("演示数据"))
        // 旧签名行为不变
        assertEquals(listOf("演示条目"), repo.explore(SOURCE_ID, 0))
    }

    @Test
    fun `解析异常走兜底且保留错误类型`() = runTest {
        val repo = newRepo(failParse = true)
        val result = repo.searchResult(SOURCE_ID, "关键词")

        val fallback = result as? ResultState.Fallback
        assertTrue(fallback != null, "解析异常时应返回 Fallback")
        assertEquals(listOf("演示条目"), fallback.data)
        assertEquals("搜索解析失败：模拟解析异常", fallback.failure.message)
    }

    @Test
    fun `缓存清空后重新抓取`() = runTest {
        val cache = TtlCache<List<String>>()
        val repo = newRepo(cache = cache)
        repo.explore(SOURCE_ID, 0)
        repo.clearCache()
        assertEquals(0, cache.size())
        assertEquals(ResultState.Success(listOf("真实条目")), repo.exploreResult(SOURCE_ID, 0))
    }
}
