package com.aurorahub.app.core.data.model

import kotlinx.serialization.Serializable

/** 小说 */
@Serializable
data class BookInfo(
    val sourceId: String,
    val id: String, // 相对 detailUrl（已绝对化）
    val name: String,
    val author: String = "",
    val cover: String = "",
    val intro: String = "",
    val status: String = "",
)

@Serializable
data class ChapterInfo(
    val index: Int,
    val title: String,
    val url: String,
)

@Serializable
data class NovelChapterContent(
    val title: String,
    val paragraphs: List<String>,
    val nextUrl: String? = null,
)

/** 漫画 */
@Serializable
data class ComicInfo(
    val sourceId: String,
    val id: String,
    val name: String,
    val author: String = "",
    val cover: String = "",
    val intro: String = "",
)

@Serializable
data class ComicChapter(
    val index: Int,
    val title: String,
    val url: String,
)

/** 视频 */
@Serializable
data class VideoInfo(
    val sourceId: String,
    val id: String,
    val name: String,
    val cover: String = "",
    val intro: String = "",
    val duration: String = "",
    val views: String = "",
    val playUrl: String = "",
)

/** 直播 */
@Serializable
data class LiveRoomInfo(
    val sourceId: String,
    val id: String,
    val name: String,
    val cover: String = "",
    val viewers: String = "",
    val category: String = "",
    val streamUrl: String = "",
)

/** 历史/收藏通用条目 */
@Serializable
data class MediaHistoryItem(
    val kind: Kind,
    val sourceId: String,
    val id: String,
    val name: String,
    val cover: String,
    val detailRoute: String,
    val timestamp: Long,
) {
    @Serializable
    enum class Kind { NOVEL, COMIC, VIDEO, LIVE }

    companion object {
        fun kindOf(route: String): Kind? = when {
            route.startsWith("novel/") -> Kind.NOVEL
            route.startsWith("comic/") -> Kind.COMIC
            route.startsWith("video/") -> Kind.VIDEO
            route.startsWith("live/") -> Kind.LIVE
            else -> null
        }
    }
}

/** 阅读器设置 */
@Serializable
data class ReaderSettings(
    val fontSizeSp: Int = 18,
    val lineHeightSp: Int = 30,
    val themeIndex: Int = 0, // 0 白 1 羊皮纸 2 护眼绿 3 夜间
    val verticalMode: Boolean = false, // false 横翻分页 / true 竖排滚动
)
