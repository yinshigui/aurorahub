package com.aurorahub.app.core.data

import com.aurorahub.app.core.data.model.BookInfo
import com.aurorahub.app.core.data.model.ChapterInfo
import com.aurorahub.app.core.data.model.ComicChapter
import com.aurorahub.app.core.data.model.ComicInfo
import com.aurorahub.app.core.data.model.LiveRoomInfo
import com.aurorahub.app.core.data.model.NovelChapterContent
import com.aurorahub.app.core.data.model.VideoInfo
import com.aurorahub.app.core.network.Http
import com.aurorahub.app.core.source.SourceManager
import com.aurorahub.app.core.source.model.ContentSource
import com.aurorahub.app.core.source.model.ExploreGroup
import com.aurorahub.app.core.source.model.RuleSet
import com.aurorahub.app.core.source.model.SearchRules
import com.aurorahub.app.core.source.rule.RuleEngine

/**
 * 仓储层：源规则解析 + 失败自动兜底 BuiltinData。
 *
 * M2/R04：所有频道共用的 explore/search/fetchList/缓存骨架已上移到 [BaseRepository]；
 * 这里只保留频道特有规则（字段映射、详情、目录、正文/页图/直播间）与公开签名。
 * 旧方法全部委派给新增的 `xxxResult()`，UI 可按需读取错误态。
 * 所有失败路径仍走 withFailureLog，M1 日志链未删除。
 */
private fun picsumCover(seed: String, w: Int = 300, h: Int = 400): String =
    "https://picsum.photos/seed/${seed.hashCode().let { if (it < 0) "n${-it}" else "$it" }}/$w/$h"

// ================================ 小说 ================================

class NovelRepository(
    private val http: Http,
    engine: RuleEngine,
    private val sources: SourceManager,
) : BaseRepository<BookInfo>(engine, { id -> sources.byId(id) }) {

    private val tocCache = TtlCache<List<ChapterInfo>>()

    override val channel: String = "小说"

    override fun fallbackList(): List<BookInfo> = BuiltinData.novels

    override fun itemId(item: BookInfo): String = item.id

    override fun exploreGroups(src: ContentSource): List<ExploreGroup> = src.novel?.explores.orEmpty()

    override fun searchRules(src: ContentSource): SearchRules? = src.novel?.search

    override fun matchesKey(item: BookInfo, key: String): Boolean =
        item.name.contains(key, true) || item.author.contains(key, true)

    override suspend fun parseItems(
        ctx: RuleEngine.Ctx,
        rules: RuleSet,
        sourceId: String,
    ): List<BookInfo> = engine.evalNodes(rules.list, ctx).mapNotNull { node ->
        val name = engine.evalString(rules.name, node)
        if (name.isBlank()) return@mapNotNull null
        val id = engine.evalUrl(rules.detailUrl, node).ifBlank { name }
        BookInfo(
            sourceId = sourceId, id = id, name = name,
            author = engine.evalString(rules.author, node),
            cover = engine.evalUrl(rules.cover, node).ifBlank { picsumCover(id) },
            intro = engine.evalString(rules.intro, node),
            status = engine.evalString(rules.extra1, node),
        )
    }

    private fun builtinDetail(bookId: String): BookInfo =
        BuiltinData.novelById(bookId) ?: BuiltinData.novels.first()

    suspend fun detail(sourceId: String, bookId: String): BookInfo =
        detailResult(sourceId, bookId).valueOr(builtinDetail(bookId))

    suspend fun detailResult(sourceId: String, bookId: String): ResultState<BookInfo> {
        val cached = findCached(bookId)
        if (cached != null) return ResultState.Success(enrich(cached))

        val src = findSource(sourceId)
        val dr = src?.novel?.detail
        if (src == null || dr == null) {
            return ResultState.Fallback(builtinDetail(bookId), DataFailure.missingRule(channel, sourceId))
        }
        val outcome = runCatching {
            val ctx = engine.fetchCtx(bookId, src.charset)
            BookInfo(
                sourceId = sourceId, id = bookId,
                name = engine.evalString(dr.name, ctx).ifBlank { "未命名作品" },
                author = engine.evalString(dr.author, ctx),
                cover = engine.evalUrl(dr.cover, ctx).ifBlank { picsumCover(bookId) },
                intro = engine.evalString(dr.intro, ctx),
                status = engine.evalString(dr.status, ctx),
            )
        }.withFailureLog("详情解析失败")

        val error = outcome.exceptionOrNull()
        if (error != null) {
            return ResultState.Fallback(builtinDetail(bookId), DataFailure.from(error, "详情解析失败"))
        }
        return ResultState.Success(outcome.getOrThrow())
    }

    suspend fun toc(sourceId: String, book: BookInfo): List<ChapterInfo> =
        tocResult(sourceId, book).valueOr(BuiltinData.novelToc(book))

    suspend fun tocResult(sourceId: String, book: BookInfo): ResultState<List<ChapterInfo>> {
        tocCache.get(book.id)?.let { return ResultState.Success(it) }

        val src = findSource(sourceId)
        val cr = src?.novel?.content
        if (src == null || cr == null) {
            return ResultState.Fallback(BuiltinData.novelToc(book), DataFailure.missingRule(channel, sourceId))
        }

        val parsed: List<ChapterInfo> = if (cr.tocList.isNullOrBlank()) {
            listOf(ChapterInfo(0, book.name, book.id))
        } else {
            val outcome = runCatching {
                val ctx = engine.fetchCtx(book.id, src.charset)
                engine.evalNodes(cr.tocList, ctx).mapIndexedNotNull { i, node ->
                    val href = engine.evalUrl(cr.tocHrefRule, node)
                    if (href.isBlank()) null
                    else ChapterInfo(i, engine.evalString(cr.tocName, node).ifBlank { "第${i + 1}章" }, href)
                }.take(200)
            }.withFailureLog("列表/章节解析失败")

            val error = outcome.exceptionOrNull()
            if (error != null) {
                // 失败结果不写缓存，UI 的「重试」按钮可以真正重新抓取
                return ResultState.Fallback(
                    BuiltinData.novelToc(book),
                    DataFailure.from(error, "列表/章节解析失败"),
                )
            }
            outcome.getOrThrow()
        }

        if (parsed.isEmpty()) {
            return ResultState.Fallback(
                BuiltinData.novelToc(book),
                DataFailure.empty(channel, "章节解析"),
            )
        }
        tocCache.put(book.id, parsed)
        return ResultState.Success(parsed)
    }

    suspend fun content(sourceId: String, book: BookInfo, chapter: ChapterInfo): NovelChapterContent =
        contentResult(sourceId, book, chapter).valueOr(BuiltinData.novelContent(book, chapter))

    suspend fun contentResult(
        sourceId: String,
        book: BookInfo,
        chapter: ChapterInfo,
    ): ResultState<NovelChapterContent> {
        val src = findSource(sourceId)
        val cr = src?.novel?.content
        if (src == null || cr == null) {
            return ResultState.Fallback(
                BuiltinData.novelContent(book, chapter),
                DataFailure.missingRule(channel, sourceId),
            )
        }
        val outcome = runCatching {
            val ctx = engine.fetchCtx(chapter.url, src.charset)
            val paras = engine.evalStrings(cr.contentList, ctx).toMutableList()
            // 内容分页跟随（最多 3 页）
            var pageCtx = ctx
            repeat(3) {
                val next = cr.nextContentPage?.let { rule -> engine.evalUrl(rule, pageCtx) }
                    ?.takeIf { it.isNotBlank() } ?: return@repeat
                pageCtx = engine.fetchCtx(next, src.charset)
                paras += engine.evalStrings(cr.contentList, pageCtx)
            }
            NovelChapterContent(chapter.title, paras.ifEmpty { BuiltinData.novelContent(book, chapter).paragraphs })
        }.withFailureLog("详情解析失败")

        val error = outcome.exceptionOrNull()
        if (error != null) {
            return ResultState.Fallback(
                BuiltinData.novelContent(book, chapter),
                DataFailure.from(error, "详情解析失败"),
            )
        }
        val value = outcome.getOrThrow()
        return if (value.paragraphs.isEmpty()) {
            ResultState.Fallback(
                BuiltinData.novelContent(book, chapter),
                DataFailure.empty(channel, "正文解析"),
            )
        } else {
            ResultState.Success(value)
        }
    }

    private suspend fun enrich(cached: BookInfo): BookInfo {
        val src = sources.byId(cached.sourceId) ?: return cached
        val dr = src.novel?.detail ?: return cached
        return runCatching {
            val ctx = engine.fetchCtx(cached.id, src.charset)
            cached.copy(
                name = engine.evalString(dr.name, ctx).ifBlank { cached.name },
                author = engine.evalString(dr.author, ctx).ifBlank { cached.author },
                cover = engine.evalUrl(dr.cover, ctx).ifBlank { cached.cover },
                intro = engine.evalString(dr.intro, ctx).ifBlank { cached.intro },
                status = engine.evalString(dr.status, ctx).ifBlank { cached.status },
            )
        }.withFailureLog("缓存补全详情失败").getOrDefault(cached)
    }
}

// ================================ 漫画 ================================

class ComicsRepository(
    private val http: Http,
    engine: RuleEngine,
    private val sources: SourceManager,
) : BaseRepository<ComicInfo>(engine, { id -> sources.byId(id) }) {

    private val pagesCache = TtlCache<List<String>>()

    override val channel: String = "漫画"

    override fun fallbackList(): List<ComicInfo> = BuiltinData.comics

    override fun itemId(item: ComicInfo): String = item.id

    override fun exploreGroups(src: ContentSource): List<ExploreGroup> = src.comic?.explores.orEmpty()

    override fun searchRules(src: ContentSource): SearchRules? = src.comic?.search

    override fun matchesKey(item: ComicInfo, key: String): Boolean = item.name.contains(key, true)

    override suspend fun parseItems(
        ctx: RuleEngine.Ctx,
        rules: RuleSet,
        sourceId: String,
    ): List<ComicInfo> = engine.evalNodes(rules.list, ctx).mapNotNull { node ->
        val name = engine.evalString(rules.name, node)
        if (name.isBlank()) return@mapNotNull null
        val id = engine.evalUrl(rules.detailUrl, node).ifBlank { name }
        ComicInfo(
            sourceId = sourceId, id = id, name = name,
            author = engine.evalString(rules.author, node),
            cover = engine.evalUrl(rules.cover, node).ifBlank { picsumCover(id) },
            intro = engine.evalString(rules.intro, node),
        )
    }

    suspend fun detail(sourceId: String, comicId: String): ComicInfo =
        detailResult(sourceId, comicId).valueOr(BuiltinData.comics.first())

    suspend fun detailResult(sourceId: String, comicId: String): ResultState<ComicInfo> {
        val cached = findCached(comicId)
        if (cached != null) return ResultState.Success(enrichCached(cached, sourceId))

        val builtin = BuiltinData.comicById(comicId)
        if (builtin != null) {
            return ResultState.Fallback(builtin, DataFailure.missingRule(channel, sourceId))
        }
        val src = findSource(sourceId)
        val dr = src?.comic?.detail
        if (src == null || dr == null) {
            return ResultState.Fallback(BuiltinData.comics.first(), DataFailure.missingRule(channel, sourceId))
        }

        val outcome = runCatching {
            val ctx = engine.fetchCtx(comicId, src.charset)
            ComicInfo(
                sourceId = sourceId, id = comicId,
                name = engine.evalString(dr.name, ctx).ifBlank { "未命名作品" },
                author = engine.evalString(dr.author, ctx),
                cover = engine.evalUrl(dr.cover, ctx).ifBlank { picsumCover(comicId) },
                intro = engine.evalString(dr.intro, ctx),
            )
        }.withFailureLog("详情解析失败")

        val error = outcome.exceptionOrNull()
        if (error != null) {
            return ResultState.Fallback(
                BuiltinData.comics.first(),
                DataFailure.from(error, "详情解析失败"),
            )
        }
        return ResultState.Success(outcome.getOrThrow())
    }

    suspend fun chapters(sourceId: String, comic: ComicInfo): List<ComicChapter> =
        chaptersResult(sourceId, comic).valueOr(listOf(defaultChapter(sourceId, comic)))

    suspend fun chaptersResult(sourceId: String, comic: ComicInfo): ResultState<List<ComicChapter>> {
        val src = findSource(sourceId)
        val clr = src?.comic?.chapters
        if (src == null || clr == null || clr.list.isNullOrBlank()) {
            // 单章模式：内容页 = 源站列表页（内置书封画廊即如此设计），不属于失败态
            return ResultState.Success(listOf(ComicChapter(0, "全一话", src?.baseUrl?.takeIf { it.isNotBlank() } ?: comic.id)))
        }
        val outcome = runCatching {
            val ctx = engine.fetchCtx(
                clr.tocHref?.let { engine.buildUrl(it, emptyMap()) } ?: comic.id,
                src.charset,
            )
            engine.evalNodes(clr.list, ctx).mapIndexedNotNull { i, node ->
                val href = engine.evalUrl(clr.href, node)
                if (href.isBlank()) null
                else ComicChapter(i, engine.evalString(clr.name, node).ifBlank { "第${i + 1}话" }, href)
            }.take(200)
        }.withFailureLog("章节解析失败")

        val error = outcome.exceptionOrNull()
        if (error != null) {
            return ResultState.Fallback(listOf(defaultChapter(sourceId, comic)), DataFailure.from(error, "章节解析失败"))
        }
        val items = outcome.getOrThrow()
        return if (items.isEmpty()) {
            ResultState.Fallback(listOf(defaultChapter(sourceId, comic)), DataFailure.empty(channel, "章节解析"))
        } else {
            ResultState.Success(items)
        }
    }

    suspend fun pages(sourceId: String, comic: ComicInfo, chapter: ComicChapter): List<String> =
        pagesResult(sourceId, comic, chapter).valueOr(BuiltinData.comicPages(comic))

    suspend fun pagesResult(
        sourceId: String,
        comic: ComicInfo,
        chapter: ComicChapter,
    ): ResultState<List<String>> {
        pagesCache.get(chapter.url)?.let { return ResultState.Success(it) }

        val src = findSource(sourceId)
        val pr = src?.comic?.pages
        if (src == null || pr == null) {
            return ResultState.Fallback(BuiltinData.comicPages(comic), DataFailure.missingRule(channel, sourceId))
        }
        val outcome = runCatching {
            val ctx = engine.fetchCtx(chapter.url, src.charset)
            engine.evalStrings(pr.list, ctx)
        }.withFailureLog("列表/章节解析失败")

        val error = outcome.exceptionOrNull()
        if (error != null) {
            return ResultState.Fallback(
                BuiltinData.comicPages(comic),
                DataFailure.from(error, "列表/章节解析失败"),
            )
        }
        val pages = outcome.getOrThrow()
        if (pages.isEmpty()) {
            return ResultState.Fallback(BuiltinData.comicPages(comic), DataFailure.empty(channel, "页图解析"))
        }
        pagesCache.put(chapter.url, pages)
        return ResultState.Success(pages)
    }

    private fun defaultChapter(sourceId: String, comic: ComicInfo): ComicChapter =
        ComicChapter(0, "全一话", findSource(sourceId)?.baseUrl?.takeIf { it.isNotBlank() } ?: comic.id)

    private suspend fun enrichCached(cached: ComicInfo, sourceId: String): ComicInfo {
        val src = sources.byId(sourceId) ?: return cached
        val dr = src.comic?.detail ?: return cached
        return runCatching {
            val ctx = engine.fetchCtx(cached.id, src.charset)
            cached.copy(
                name = engine.evalString(dr.name, ctx).ifBlank { cached.name },
                intro = engine.evalString(dr.intro, ctx).ifBlank { cached.intro },
                cover = engine.evalUrl(dr.cover, ctx).ifBlank { cached.cover },
            )
        }.withFailureLog("缓存补全详情失败").getOrDefault(cached)
    }
}

// ================================ 视频 ================================

class VideosRepository(
    private val http: Http,
    engine: RuleEngine,
    private val sources: SourceManager,
) : BaseRepository<VideoInfo>(engine, { id -> sources.byId(id) }) {

    override val channel: String = "视频"

    override fun fallbackList(): List<VideoInfo> = BuiltinData.videos

    override fun itemId(item: VideoInfo): String = item.id

    override fun exploreGroups(src: ContentSource): List<ExploreGroup> = src.video?.explores.orEmpty()

    override fun searchRules(src: ContentSource): SearchRules? = src.video?.search

    override fun matchesKey(item: VideoInfo, key: String): Boolean = item.name.contains(key, true)

    override suspend fun parseItems(
        ctx: RuleEngine.Ctx,
        rules: RuleSet,
        sourceId: String,
    ): List<VideoInfo> = engine.evalNodes(rules.list, ctx).mapNotNull { node ->
        val name = engine.evalString(rules.name, node)
        if (name.isBlank()) return@mapNotNull null
        val id = engine.evalUrl(rules.detailUrl, node).ifBlank { name }
        VideoInfo(
            sourceId = sourceId, id = id, name = name,
            cover = engine.evalUrl(rules.cover, node).ifBlank { picsumCover(id, 480, 270) },
            intro = engine.evalString(rules.intro, node),
            duration = engine.evalString(rules.extra1, node),
            views = engine.evalString(rules.extra2, node),
            playUrl = engine.evalUrl(rules.playUrl, node),
        )
    }

    private fun builtinDetail(videoId: String): VideoInfo =
        BuiltinData.videoById(videoId) ?: BuiltinData.videos.first()

    suspend fun detail(sourceId: String, videoId: String): VideoInfo =
        detailResult(sourceId, videoId).valueOr(builtinDetail(videoId))

    suspend fun detailResult(sourceId: String, videoId: String): ResultState<VideoInfo> {
        val cached = findCached(videoId)
        if (cached != null) return ResultState.Success(cached)

        val src = findSource(sourceId)
        if (src != null && src.video?.explores?.isNotEmpty() == true) {
            val outcome = runCatching {
                src.video?.explores?.forEach { group ->
                    val ctx = engine.fetchCtx(group.url, src.charset)
                    parseItems(ctx, group.rules, src.id).firstOrNull { it.id == videoId }
                        ?.let { return@runCatching it }
                }
                null
            }.withFailureLog("视频详情遍历源失败")

            val error = outcome.exceptionOrNull()
            if (error != null) {
                return ResultState.Fallback(builtinDetail(videoId), DataFailure.from(error, "视频详情遍历源失败"))
            }
            val found = outcome.getOrNull()
            if (found != null) return ResultState.Success(found)
        }
        return ResultState.Fallback(builtinDetail(videoId), DataFailure.missingRule(channel, sourceId))
    }
}

// ================================ 直播 ================================

class LivesRepository(
    private val http: Http,
    engine: RuleEngine,
    private val sources: SourceManager,
) : BaseRepository<LiveRoomInfo>(engine, { id -> sources.byId(id) }) {

    override val channel: String = "直播"

    override fun fallbackList(): List<LiveRoomInfo> = BuiltinData.liveRooms

    override fun itemId(item: LiveRoomInfo): String = item.id

    override fun exploreGroups(src: ContentSource): List<ExploreGroup> = src.live?.explores.orEmpty()

    override fun searchRules(src: ContentSource): SearchRules? = src.live?.search

    override fun matchesKey(item: LiveRoomInfo, key: String): Boolean =
        item.name.contains(key, true) || item.category.contains(key, true)

    /** 保持 M1 行为：兜底搜索仅按房间名过滤。 */
    override fun fallbackSearch(key: String): List<LiveRoomInfo> =
        fallbackList().filter { it.name.contains(key, true) }.ifEmpty { fallbackList() }

    override suspend fun parseItems(
        ctx: RuleEngine.Ctx,
        rules: RuleSet,
        sourceId: String,
    ): List<LiveRoomInfo> = engine.evalNodes(rules.list, ctx).mapNotNull { node ->
        val name = engine.evalString(rules.name, node)
        if (name.isBlank()) return@mapNotNull null
        val id = engine.evalUrl(rules.detailUrl, node).ifBlank { name }
        LiveRoomInfo(
            sourceId = sourceId, id = id, name = name,
            cover = engine.evalUrl(rules.cover, node).ifBlank { picsumCover(id, 480, 270) },
            viewers = engine.evalString(rules.extra1, node),
            category = engine.evalString(rules.intro, node),
            streamUrl = engine.evalUrl(rules.playUrl, node).ifBlank { id },
        )
    }

    private fun builtinRoom(roomId: String): LiveRoomInfo =
        BuiltinData.liveById(roomId) ?: BuiltinData.liveRooms.first()

    suspend fun room(sourceId: String, roomId: String): LiveRoomInfo =
        roomResult(sourceId, roomId).valueOr(builtinRoom(roomId))

    suspend fun roomResult(sourceId: String, roomId: String): ResultState<LiveRoomInfo> {
        val cached = findCached(roomId)
        if (cached != null) return ResultState.Success(cached)

        val src = findSource(sourceId)
        if (src != null && src.live?.explores?.isNotEmpty() == true) {
            val outcome = runCatching {
                src.live?.explores?.forEach { group ->
                    val ctx = engine.fetchCtx(group.url, src.charset)
                    parseItems(ctx, group.rules, src.id).firstOrNull { it.id == roomId }
                        ?.let { return@runCatching it }
                }
                null
            }.withFailureLog("直播间遍历源失败")

            val error = outcome.exceptionOrNull()
            if (error != null) {
                return ResultState.Fallback(builtinRoom(roomId), DataFailure.from(error, "直播间遍历源失败"))
            }
            val found = outcome.getOrNull()
            if (found != null) return ResultState.Success(found)
        }
        return ResultState.Fallback(builtinRoom(roomId), DataFailure.missingRule(channel, sourceId))
    }
}
