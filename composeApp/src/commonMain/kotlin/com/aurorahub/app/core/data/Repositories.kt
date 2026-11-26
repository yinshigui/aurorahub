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
import com.aurorahub.app.core.source.model.RuleSet
import com.aurorahub.app.core.source.rule.RuleEngine

/**
 * 仓储层：源规则解析 + 失败自动兜底 BuiltinData。
 * 列表解析结果缓存在内存，供详情"免二跳"复用。
 */
private fun picsumCover(seed: String, w: Int = 300, h: Int = 400): String =
    "https://picsum.photos/seed/${seed.hashCode().let { if (it < 0) "n${-it}" else "$it" }}/$w/$h"

// ================================ 小说 ================================

class NovelRepository(
    private val http: Http,
    private val engine: RuleEngine,
    private val sources: SourceManager,
) {
    internal val listCache = mutableMapOf<String, List<BookInfo>>()
    private val tocCache = mutableMapOf<String, List<ChapterInfo>>()

    suspend fun explore(sourceId: String, groupIndex: Int): List<BookInfo> {
        val src = sources.byId(sourceId) ?: return BuiltinData.novels
        val group = src.novel?.explores?.getOrNull(groupIndex) ?: return BuiltinData.novels
        return runCatching { fetchList(src, group.url, group.rules, "$sourceId:explore$groupIndex") }
            .getOrNull()?.takeIf { it.isNotEmpty() } ?: BuiltinData.novels
    }

    suspend fun search(sourceId: String, key: String): List<BookInfo> {
        val src = sources.byId(sourceId) ?: return BuiltinData.novels
        val search = src.novel?.search ?: return BuiltinData.novels
        return runCatching {
            val url = engine.buildUrl(search.urlTemplate, mapOf("key" to key, "page" to "1"))
            val ctx = engine.fetchCtx(url, src.charset)
            var items = parseItems(ctx, search.rules, sourceId)
            if (search.clientFilter) {
                items = items.filter { it.name.contains(key, true) || it.author.contains(key, true) }
            }
            items
        }.getOrNull()?.takeIf { it.isNotEmpty() } ?: BuiltinData.novels.filter {
            it.name.contains(key, true) || it.author.contains(key, true)
        }.ifEmpty { BuiltinData.novels }
    }

    suspend fun detail(sourceId: String, bookId: String): BookInfo {
        cachedBook(bookId)?.let { cached ->
            return enrich(cached)
        }
        val src = sources.byId(sourceId)
        val dr = src?.novel?.detail
        if (src == null || dr == null) return BuiltinData.novelById(bookId) ?: BuiltinData.novels.first()
        return runCatching {
            val ctx = engine.fetchCtx(bookId, src.charset)
            BookInfo(
                sourceId = sourceId, id = bookId,
                name = engine.evalString(dr.name, ctx).ifBlank { "未命名作品" },
                author = engine.evalString(dr.author, ctx),
                cover = engine.evalUrl(dr.cover, ctx).ifBlank { picsumCover(bookId) },
                intro = engine.evalString(dr.intro, ctx),
                status = engine.evalString(dr.status, ctx),
            )
        }.getOrElse { BuiltinData.novelById(bookId) ?: BuiltinData.novels.first() }
    }

    suspend fun toc(sourceId: String, book: BookInfo): List<ChapterInfo> {
        tocCache[book.id]?.let { return it }
        val src = sources.byId(sourceId)
        val cr = src?.novel?.content
        if (src == null || cr == null) return BuiltinData.novelToc(book)
        val result = if (cr.tocList.isNullOrBlank()) {
            listOf(ChapterInfo(0, book.name, book.id))
        } else runCatching {
            val ctx = engine.fetchCtx(book.id, src.charset)
            engine.evalNodes(cr.tocList, ctx).mapIndexedNotNull { i, node ->
                val href = engine.evalUrl(cr.tocHrefRule, node)
                if (href.isBlank()) null
                else ChapterInfo(i, engine.evalString(cr.tocName, node).ifBlank { "第${i + 1}章" }, href)
            }.take(200)
        }.getOrNull().orEmpty()
        val toc = result.ifEmpty { BuiltinData.novelToc(book) }
        tocCache[book.id] = toc
        return toc
    }

    suspend fun content(sourceId: String, book: BookInfo, chapter: ChapterInfo): NovelChapterContent {
        val src = sources.byId(sourceId)
        val cr = src?.novel?.content
        if (src == null || cr == null) return BuiltinData.novelContent(book, chapter)
        return runCatching {
            val ctx = engine.fetchCtx(chapter.url, src.charset)
            val paras = engine.evalStrings(cr.contentList, ctx).toMutableList()
            // 内容分页跟随（最多 3 页）
            var pageCtx = ctx
            repeat(3) {
                val next = cr.nextContentPage?.let { engine.evalUrl(it, pageCtx) }?.takeIf { it.isNotBlank() } ?: return@repeat
                pageCtx = engine.fetchCtx(next, src.charset)
                paras += engine.evalStrings(cr.contentList, pageCtx)
            }
            NovelChapterContent(chapter.title, paras.ifEmpty { BuiltinData.novelContent(book, chapter).paragraphs })
        }.getOrElse { BuiltinData.novelContent(book, chapter) }
    }

    private suspend fun fetchList(src: ContentSource, url: String, rules: RuleSet, cacheKey: String): List<BookInfo> {
        val ctx = engine.fetchCtx(url, src.charset)
        val items = parseItems(ctx, rules, src.id)
        if (items.isNotEmpty()) listCache[cacheKey] = items
        return items
    }

    private suspend fun parseItems(ctx: RuleEngine.Ctx, rules: RuleSet, sourceId: String): List<BookInfo> =
        engine.evalNodes(rules.list, ctx).mapNotNull { node ->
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

    private fun cachedBook(bookId: String): BookInfo? =
        listCache.values.flatten().firstOrNull { it.id == bookId }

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
        }.getOrDefault(cached)
    }
}

// ================================ 漫画 ================================

class ComicsRepository(
    private val http: Http,
    private val engine: RuleEngine,
    private val sources: SourceManager,
) {
    internal val listCache = mutableMapOf<String, List<ComicInfo>>()
    private val pagesCache = mutableMapOf<String, List<String>>()

    suspend fun explore(sourceId: String, groupIndex: Int): List<ComicInfo> {
        val src = sources.byId(sourceId) ?: return BuiltinData.comics
        val group = src.comic?.explores?.getOrNull(groupIndex) ?: return BuiltinData.comics
        return runCatching { fetchList(src, group.url, group.rules, "$sourceId:explore$groupIndex") }
            .getOrNull()?.takeIf { it.isNotEmpty() } ?: BuiltinData.comics
    }

    suspend fun search(sourceId: String, key: String): List<ComicInfo> {
        val src = sources.byId(sourceId) ?: return BuiltinData.comics
        val search = src.comic?.search ?: return BuiltinData.comics
        return runCatching {
            val url = engine.buildUrl(search.urlTemplate, mapOf("key" to key, "page" to "1"))
            val ctx = engine.fetchCtx(url, src.charset)
            var items = parseItems(ctx, search.rules, sourceId)
            if (search.clientFilter) items = items.filter { it.name.contains(key, true) }
            items
        }.getOrNull()?.takeIf { it.isNotEmpty() } ?: BuiltinData.comics.filter { it.name.contains(key, true) }
            .ifEmpty { BuiltinData.comics }
    }

    suspend fun detail(sourceId: String, comicId: String): ComicInfo {
        val cached = listCache.values.flatten().firstOrNull { it.id == comicId }
        if (cached != null) {
            val src = sources.byId(sourceId) ?: return cached
            val dr = src.comic?.detail ?: return cached
            return runCatching {
                val ctx = engine.fetchCtx(comicId, src.charset)
                cached.copy(
                    name = engine.evalString(dr.name, ctx).ifBlank { cached.name },
                    intro = engine.evalString(dr.intro, ctx).ifBlank { cached.intro },
                    cover = engine.evalUrl(dr.cover, ctx).ifBlank { cached.cover },
                )
            }.getOrDefault(cached)
        }
        BuiltinData.comicById(comicId)?.let { return it }
        val src = sources.byId(sourceId)
        val dr = src?.comic?.detail
        if (src == null || dr == null) return BuiltinData.comics.first()
        return runCatching {
            val ctx = engine.fetchCtx(comicId, src.charset)
            ComicInfo(
                sourceId = sourceId, id = comicId,
                name = engine.evalString(dr.name, ctx).ifBlank { "未命名作品" },
                author = engine.evalString(dr.author, ctx),
                cover = engine.evalUrl(dr.cover, ctx).ifBlank { picsumCover(comicId) },
                intro = engine.evalString(dr.intro, ctx),
            )
        }.getOrElse { BuiltinData.comics.first() }
    }

    suspend fun chapters(sourceId: String, comic: ComicInfo): List<ComicChapter> {
        val src = sources.byId(sourceId)
        val clr = src?.comic?.chapters
        if (src == null || clr == null || clr.list.isNullOrBlank()) {
            // 单章模式：内容页 = 源站列表页（内置书封画廊即如此设计）
            return listOf(ComicChapter(0, "全一话", src?.baseUrl?.takeIf { it.isNotBlank() } ?: comic.id))
        }
        return runCatching {
            val ctx = engine.fetchCtx(clr.tocHref?.let { engine.buildUrl(it, emptyMap()) } ?: comic.id, src.charset)
            engine.evalNodes(clr.list, ctx).mapIndexedNotNull { i, node ->
                val href = engine.evalUrl(clr.href, node)
                if (href.isBlank()) null
                else ComicChapter(i, engine.evalString(clr.name, node).ifBlank { "第${i + 1}话" }, href)
            }.take(200)
        }.getOrNull()?.takeIf { it.isNotEmpty() } ?: listOf(ComicChapter(0, "全一话", src.baseUrl))
    }

    suspend fun pages(sourceId: String, comic: ComicInfo, chapter: ComicChapter): List<String> {
        pagesCache[chapter.url]?.let { return it }
        val src = sources.byId(sourceId)
        val pr = src?.comic?.pages
        if (src == null || pr == null) return BuiltinData.comicPages(comic)
        val result = runCatching {
            val ctx = engine.fetchCtx(chapter.url, src.charset)
            engine.evalStrings(pr.list, ctx)
        }.getOrNull().orEmpty()
        val pages = result.ifEmpty { BuiltinData.comicPages(comic) }
        pagesCache[chapter.url] = pages
        return pages
    }

    private suspend fun fetchList(src: ContentSource, url: String, rules: RuleSet, cacheKey: String): List<ComicInfo> {
        val ctx = engine.fetchCtx(url, src.charset)
        val items = parseItems(ctx, rules, src.id)
        if (items.isNotEmpty()) listCache[cacheKey] = items
        return items
    }

    private suspend fun parseItems(ctx: RuleEngine.Ctx, rules: RuleSet, sourceId: String): List<ComicInfo> =
        engine.evalNodes(rules.list, ctx).mapNotNull { node ->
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
}

// ================================ 视频 ================================

class VideosRepository(
    private val http: Http,
    private val engine: RuleEngine,
    private val sources: SourceManager,
) {
    internal val listCache = mutableMapOf<String, List<VideoInfo>>()

    suspend fun explore(sourceId: String, groupIndex: Int): List<VideoInfo> {
        val src = sources.byId(sourceId) ?: return BuiltinData.videos
        val group = src.video?.explores?.getOrNull(groupIndex) ?: return BuiltinData.videos
        return runCatching { fetchList(src, group.url, group.rules, "$sourceId:explore$groupIndex") }
            .getOrNull()?.takeIf { it.isNotEmpty() } ?: BuiltinData.videos
    }

    suspend fun search(sourceId: String, key: String): List<VideoInfo> {
        val src = sources.byId(sourceId) ?: return BuiltinData.videos
        val search = src.video?.search ?: return BuiltinData.videos
        return runCatching {
            val url = engine.buildUrl(search.urlTemplate, mapOf("key" to key, "page" to "1"))
            val ctx = engine.fetchCtx(url, src.charset)
            var items = parseItems(ctx, search.rules, sourceId)
            if (search.clientFilter) items = items.filter { it.name.contains(key, true) }
            items
        }.getOrNull()?.takeIf { it.isNotEmpty() } ?: BuiltinData.videos.filter { it.name.contains(key, true) }
            .ifEmpty { BuiltinData.videos }
    }

    suspend fun detail(sourceId: String, videoId: String): VideoInfo {
        listCache.values.flatten().firstOrNull { it.id == videoId }?.let { return it }
        val src = sources.byId(sourceId)
        val rules = src?.video?.explores?.firstOrNull()?.rules
        if (src != null && rules != null) {
            runCatching {
                src.video?.explores?.forEach { group ->
                    val ctx = engine.fetchCtx(group.url, src.charset)
                    parseItems(ctx, group.rules, src.id).firstOrNull { it.id == videoId }?.let { return it }
                }
            }
        }
        return BuiltinData.videoById(videoId) ?: BuiltinData.videos.first()
    }

    private suspend fun fetchList(src: ContentSource, url: String, rules: RuleSet, cacheKey: String): List<VideoInfo> {
        val ctx = engine.fetchCtx(url, src.charset)
        val items = parseItems(ctx, rules, src.id)
        if (items.isNotEmpty()) listCache[cacheKey] = items
        return items
    }

    private suspend fun parseItems(ctx: RuleEngine.Ctx, rules: RuleSet, sourceId: String): List<VideoInfo> =
        engine.evalNodes(rules.list, ctx).mapNotNull { node ->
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
}

// ================================ 直播 ================================

class LivesRepository(
    private val http: Http,
    private val engine: RuleEngine,
    private val sources: SourceManager,
) {
    internal val listCache = mutableMapOf<String, List<LiveRoomInfo>>()

    suspend fun explore(sourceId: String, groupIndex: Int): List<LiveRoomInfo> {
        val src = sources.byId(sourceId) ?: return BuiltinData.liveRooms
        val group = src.live?.explores?.getOrNull(groupIndex) ?: return BuiltinData.liveRooms
        return runCatching { fetchList(src, group.url, group.rules, "$sourceId:explore$groupIndex") }
            .getOrNull()?.takeIf { it.isNotEmpty() } ?: BuiltinData.liveRooms
    }

    suspend fun search(sourceId: String, key: String): List<LiveRoomInfo> {
        val src = sources.byId(sourceId) ?: return BuiltinData.liveRooms
        val search = src.live?.search ?: return BuiltinData.liveRooms
        return runCatching {
            val url = engine.buildUrl(search.urlTemplate, mapOf("key" to key, "page" to "1"))
            val ctx = engine.fetchCtx(url, src.charset)
            var items = parseItems(ctx, search.rules, sourceId)
            if (search.clientFilter) items = items.filter { it.name.contains(key, true) || it.category.contains(key, true) }
            items
        }.getOrNull()?.takeIf { it.isNotEmpty() } ?: BuiltinData.liveRooms.filter { it.name.contains(key, true) }
            .ifEmpty { BuiltinData.liveRooms }
    }

    suspend fun room(sourceId: String, roomId: String): LiveRoomInfo {
        listCache.values.flatten().firstOrNull { it.id == roomId }?.let { return it }
        val src = sources.byId(sourceId)
        if (src != null) {
            runCatching {
                src.live?.explores?.forEach { group ->
                    val ctx = engine.fetchCtx(group.url, src.charset)
                    parseItems(ctx, group.rules, src.id).firstOrNull { it.id == roomId }?.let { return it }
                }
            }
        }
        return BuiltinData.liveById(roomId) ?: BuiltinData.liveRooms.first()
    }

    private suspend fun fetchList(src: ContentSource, url: String, rules: RuleSet, cacheKey: String): List<LiveRoomInfo> {
        val ctx = engine.fetchCtx(url, src.charset)
        val items = parseItems(ctx, rules, src.id)
        if (items.isNotEmpty()) listCache[cacheKey] = items
        return items
    }

    private suspend fun parseItems(ctx: RuleEngine.Ctx, rules: RuleSet, sourceId: String): List<LiveRoomInfo> =
        engine.evalNodes(rules.list, ctx).mapNotNull { node ->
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
}
