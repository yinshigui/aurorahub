package com.aurorahub.app.core.data

import com.aurorahub.app.core.log.Log
import com.aurorahub.app.core.source.model.ContentSource
import com.aurorahub.app.core.source.model.ExploreGroup
import com.aurorahub.app.core.source.model.RuleSet
import com.aurorahub.app.core.source.model.SearchRules
import com.aurorahub.app.core.source.rule.RuleEngine

/**
 * 给既有 runCatching 链补充失败日志；不改变兜底语义。
 *
 * 从堆栈文本中取仓储层帧，既保留上下文又无需改动每处调用点；
 * stackTraceToString() 是 common stdlib API，Wasm 端同样可用。
 * M1 的全部失败日志上下文（频道列表抓取失败 / 搜索解析失败 / 详情解析失败 / …）
 * 在基类与子类中均原样保留。
 */
internal fun <T> Result<T>.withFailureLog(context: String): Result<T> = onFailure { error ->
    val caller = error.stackTraceToString()
        .lineSequence()
        .firstOrNull { it.contains("com.aurorahub.app.core.data") }
        ?.trim()
        ?: "unknown"
    Log.w("$context | $caller | ${error::class.simpleName}: ${error.message}", error)
}

/**
 * 四个频道仓储的泛型基类：统一 explore / search / fetchList / 缓存 的重复骨架。
 *
 * 刻意只抽象「真正重复」的部分：
 * - `sources.byId → runCatching → withFailureLog → BuiltinData 兜底` 的统一流程；
 * - `fetchList` 的缓存读取与写入；
 * - `explore/search` 的旧签名与新 `xxxResult()` 双轨 API。
 *
 * 各频道 detail / toc / content / chapters / pages / room 的解析逻辑差异较大，
 * 保持在这些子类中，不让基类膨胀成难以维护的模板参数集合。
 *
 * @param T 频道列表项实体类型（BookInfo / ComicInfo / VideoInfo / LiveRoomInfo）
 * @param engine 规则引擎
 * @param sourceLookup 源查询闭包；子类传 `sources::byId`，测试可注入空实现验证兜底路径
 * @param cache 列表缓存；默认 TTL 与容量来自 [CachePolicy]
 */
abstract class BaseRepository<T : Any>(
    protected val engine: RuleEngine,
    private val sourceLookup: (String) -> ContentSource?,
    protected val cache: TtlCache<List<T>> = TtlCache(),
) {

    /** 频道名，仅用于失败文案与错误分类上下文。 */
    protected abstract val channel: String

    /** 频道兜底列表，失败时替代真实数据。 */
    protected abstract fun fallbackList(): List<T>

    /** 从规则上下文解析列表项（频道特有字段差异）。 */
    protected abstract suspend fun parseItems(
        ctx: RuleEngine.Ctx,
        rules: RuleSet,
        sourceId: String,
    ): List<T>

    /** 频道的分类分组入口。 */
    protected abstract fun exploreGroups(src: ContentSource): List<ExploreGroup>

    /** 频道的搜索规则入口。 */
    protected abstract fun searchRules(src: ContentSource): SearchRules?

    /** 列表项 ID，供详情「免二跳」查缓存使用。 */
    protected abstract fun itemId(item: T): String

    /** 搜索关键字匹配，默认仅名称；小说/直播在子类扩展作者/分类。 */
    protected open fun matchesKey(item: T, key: String): Boolean = false

    /** 兜底数据的搜索过滤；默认按 [matchesKey] 过滤，无结果时返回完整兜底列表。 */
    protected open fun fallbackSearch(key: String): List<T> =
        fallbackList().filter { matchesKey(it, key) }.ifEmpty { fallbackList() }

    /** 统一源查询入口，保留子类注入能力。 */
    protected fun findSource(sourceId: String): ContentSource? = sourceLookup(sourceId)

    // ---------- 双轨 API：旧方法保持不变，内部委托给 Result 方法 ----------

    /** 旧签名保留：调用方无需改动，失败时仍返回 BuiltinData。 */
    open suspend fun explore(sourceId: String, groupIndex: Int): List<T> =
        exploreResult(sourceId, groupIndex).valueOr(fallbackList())

    /** 旧签名保留：调用方无需改动，失败时仍返回 BuiltinData。 */
    open suspend fun search(sourceId: String, key: String): List<T> =
        searchResult(sourceId, key).valueOr(fallbackList())

    /** 新签名：UI 可区分真实数据、网络失败、解析失败与演示数据。 */
    suspend fun exploreResult(sourceId: String, groupIndex: Int): ResultState<List<T>> {
        val src = findSource(sourceId)
            ?: return ResultState.Fallback(fallbackList(), DataFailure.missingSource(channel, sourceId))
        val group = exploreGroups(src).getOrNull(groupIndex)
            ?: return ResultState.Fallback(fallbackList(), DataFailure.missingRule(channel, sourceId))

        val outcome = runCatching {
            fetchList(src, group.url, group.rules, "$sourceId:explore$groupIndex")
        }.withFailureLog("频道列表抓取失败")

        val error = outcome.exceptionOrNull()
        if (error != null) {
            return ResultState.Fallback(fallbackList(), DataFailure.from(error, "频道列表抓取失败"))
        }
        val items = outcome.getOrNull().orEmpty()
        return if (items.isEmpty()) {
            ResultState.Fallback(fallbackList(), DataFailure.empty(channel, "频道列表抓取失败"))
        } else {
            ResultState.Success(items)
        }
    }

    /** 新签名：UI 可区分真实搜索结果、失败与演示数据。 */
    suspend fun searchResult(sourceId: String, key: String): ResultState<List<T>> {
        val src = findSource(sourceId)
            ?: return ResultState.Fallback(fallbackSearch(key), DataFailure.missingSource(channel, sourceId))
        val search = searchRules(src)
            ?: return ResultState.Fallback(fallbackSearch(key), DataFailure.missingRule(channel, sourceId))

        val outcome = runCatching {
            val url = engine.buildUrl(search.urlTemplate, mapOf("key" to key, "page" to "1"))
            val ctx = engine.fetchCtx(url, src.charset)
            var items = parseItems(ctx, search.rules, src.id)
            if (search.clientFilter) items = items.filter { matchesKey(it, key) }
            items
        }.withFailureLog("搜索解析失败")

        val error = outcome.exceptionOrNull()
        if (error != null) {
            return ResultState.Fallback(fallbackSearch(key), DataFailure.from(error, "搜索解析失败"))
        }
        val items = outcome.getOrNull().orEmpty()
        return if (items.isEmpty()) {
            ResultState.Fallback(fallbackSearch(key), DataFailure.empty(channel, "搜索解析失败"))
        } else {
            ResultState.Success(items)
        }
    }

    /** 抓取列表并写入 TTL/容量受控缓存；命中缓存时不再重复请求。 */
    protected suspend fun fetchList(
        src: ContentSource,
        url: String,
        rules: RuleSet,
        cacheKey: String,
    ): List<T> {
        cache.get(cacheKey)?.let { return it }
        val ctx = engine.fetchCtx(url, src.charset)
        val items = parseItems(ctx, rules, src.id)
        if (items.isNotEmpty()) cache.put(cacheKey, items)
        return items
    }

    /** 所有缓存分组中的列表项，供频道详情「免二跳」复用。 */
    protected suspend fun cachedItems(): List<T> = cache.snapshot().flatten()

    /** 按 ID 在已缓存列表中查找条目。 */
    protected suspend fun findCached(id: String): T? = cachedItems().firstOrNull { itemId(it) == id }

    /** 清空当前频道缓存（UI 强制刷新入口可调用）。 */
    suspend fun clearCache() = cache.clear()
}
