package com.aurorahub.app.ui.navigation

import kotlinx.serialization.Serializable

/** 类型安全路由参数（navigation-compose KMP 使用 SavedState，字符串参数解析统一走这里） */
@Serializable
data class NovelDetailArgs(val sourceId: String, val bookId: String)

@Serializable
data class NovelReaderArgs(val sourceId: String, val bookId: String, val chapterIndex: Int)

@Serializable
data class ComicDetailArgs(val sourceId: String, val comicId: String)

@Serializable
data class ComicReaderArgs(val sourceId: String, val comicId: String, val chapterIndex: Int)

@Serializable
data class VideoDetailArgs(val sourceId: String, val videoId: String)

@Serializable
data class LiveRoomArgs(val sourceId: String, val roomId: String)

object Routes {
    // 底部三主 Tab
    const val HOME = "home"
    const val DISCOVER = "discover"
    const val MINE = "mine"

    val topTabs = listOf(
        TabItem(HOME, "首页"),
        TabItem(DISCOVER, "发现"),
        TabItem(MINE, "我的"),
    )

    data class TabItem(val route: String, val label: String)

    // 内容频道
    const val NOVEL_STORE = "novel/store"
    const val NOVEL_DETAIL = "novel/detail/{sourceId}/{bookId}"
    const val NOVEL_READER = "novel/reader/{sourceId}/{bookId}/{chapterIndex}"

    const val COMIC_STORE = "comic/store"
    const val COMIC_DETAIL = "comic/detail/{sourceId}/{comicId}"
    const val COMIC_READER = "comic/reader/{sourceId}/{comicId}/{chapterIndex}"

    const val VIDEO_LIST = "video/list"
    const val VIDEO_DETAIL = "video/detail/{sourceId}/{videoId}"

    const val LIVE_LIST = "live/list"
    const val LIVE_ROOM = "live/room/{sourceId}/{roomId}"

    const val SHELF = "mine/shelf"
    const val HISTORY = "mine/history"
    const val FAVORITES = "mine/favorites"
    const val SOURCES = "mine/sources"
    const val SETTINGS = "mine/settings"

    fun novelDetail(sourceId: String, bookId: String) = "novel/detail/$sourceId/${bookId.encode()}"
    fun novelReader(sourceId: String, bookId: String, chapterIndex: Int) =
        "novel/reader/$sourceId/${bookId.encode()}/$chapterIndex"

    fun comicDetail(sourceId: String, comicId: String) = "comic/detail/$sourceId/${comicId.encode()}"
    fun comicReader(sourceId: String, comicId: String, chapterIndex: Int) =
        "comic/reader/$sourceId/${comicId.encode()}/$chapterIndex"

    fun videoDetail(sourceId: String, videoId: String) = "video/detail/$sourceId/${videoId.encode()}"
    fun liveRoom(sourceId: String, roomId: String) = "live/room/$sourceId/${roomId.encode()}"

    private fun String.encode(): String = buildString {
        for (b in this@encode.encodeToByteArray()) {
            val c = b.toInt()
            when (c) {
                in 'A'.code..'Z'.code, in 'a'.code..'z'.code, in '0'.code..'9'.code,
                '-'.code, '.'.code, '_'.code, '~'.code -> append(c.toChar())
                else -> append('%').append(b.toUByte().toString(16).uppercase().padStart(2, '0'))
            }
        }
    }

    /** 字符串路由 → 类型安全路由参数；非参数化路由返回 null */
    fun parseRoute(route: String): Any? = when {
        route.startsWith("novel/detail/") ->
            route.removePrefix("novel/detail/").split("/").takeIf { it.size == 2 }?.let {
                NovelDetailArgs(it[0], it[1].decode())
            }
        route.startsWith("novel/reader/") ->
            route.removePrefix("novel/reader/").split("/").takeIf { it.size == 3 }?.let {
                NovelReaderArgs(it[0], it[1].decode(), it[2].toIntOrNull() ?: 0)
            }
        route.startsWith("comic/detail/") ->
            route.removePrefix("comic/detail/").split("/").takeIf { it.size == 2 }?.let {
                ComicDetailArgs(it[0], it[1].decode())
            }
        route.startsWith("comic/reader/") ->
            route.removePrefix("comic/reader/").split("/").takeIf { it.size == 3 }?.let {
                ComicReaderArgs(it[0], it[1].decode(), it[2].toIntOrNull() ?: 0)
            }
        route.startsWith("video/detail/") ->
            route.removePrefix("video/detail/").split("/").takeIf { it.size == 2 }?.let {
                VideoDetailArgs(it[0], it[1].decode())
            }
        route.startsWith("live/room/") ->
            route.removePrefix("live/room/").split("/").takeIf { it.size == 2 }?.let {
                LiveRoomArgs(it[0], it[1].decode())
            }
        else -> null
    }

    private fun String.decode(): String = buildList {
        var i = 0
        while (i < this@decode.length) {
            val c = this@decode[i]
            if (c == '%' && i + 2 < this@decode.length) {
                this@decode.substring(i + 1, i + 3).toIntOrNull(16)?.let { add(it.toByte()) }
                i += 3
            } else {
                add(c.code.toByte())
                i += 1
            }
        }
    }.toByteArray().decodeToString()
}
