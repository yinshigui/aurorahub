package com.aurorahub.app.core.data

import com.aurorahub.app.core.data.model.BookInfo
import com.aurorahub.app.core.data.model.ChapterInfo
import com.aurorahub.app.core.data.model.ComicChapter
import com.aurorahub.app.core.data.model.ComicInfo
import com.aurorahub.app.core.data.model.LiveRoomInfo
import com.aurorahub.app.core.data.model.NovelChapterContent
import com.aurorahub.app.core.data.model.VideoInfo

/**
 * 兜底数据：任一内置源解析失败或不可达时，仓储层自动回退到这里，保证 UI 永不空白。
 */
object BuiltinData {

    const val FALLBACK_SOURCE_ID = "fallback"

    // ---------- 小说 ----------
    val novels: List<BookInfo> = listOf(
        BookInfo(FALLBACK_SOURCE_ID, "fb_novel_1", "星轨旅人", "洛清河", "https://picsum.photos/seed/novel1/300/400",
            "星际大航海时代，少年领航员在星轨尽头发现了失落文明的信标。", "连载中"),
        BookInfo(FALLBACK_SOURCE_ID, "fb_novel_2", "长安十二时辰密码", "唐隐", "https://picsum.photos/seed/novel2/300/400",
            "长安城连环奇案， Twelve hours, 一次关乎全城的追凶之旅。", "完结"),
        BookInfo(FALLBACK_SOURCE_ID, "fb_novel_3", "山海食堂", "苏念", "https://picsum.photos/seed/novel3/300/400",
            "打通山海界的小饭馆，每晚都有神怪来宵夜。", "连载中"),
        BookInfo(FALLBACK_SOURCE_ID, "fb_novel_4", "云上事务所", "顾远舟", "https://picsum.photos/seed/novel4/300/400",
            "接单解决一切离奇委托的都市异闻事务所。", "完结"),
        BookInfo(FALLBACK_SOURCE_ID, "fb_novel_5", "风起陇西之外传", "柳青崖", "https://picsum.photos/seed/novel5/300/400",
            "三国谍战外传，无名小吏的情报人生。", "完结"),
        BookInfo(FALLBACK_SOURCE_ID, "fb_novel_6", "灯塔与信天翁", "海蓝", "https://picsum.photos/seed/novel6/300/400",
            "孤岛守塔人与一位神秘来客的三十年书信。", "连载中"),
    )

    fun novelById(id: String): BookInfo? = novels.firstOrNull { it.id == id }

    fun novelToc(book: BookInfo): List<ChapterInfo> = listOf(
        ChapterInfo(0, "序章 · 启程", book.id),
        ChapterInfo(1, "第一章 · 风起", book.id),
        ChapterInfo(2, "第二章 · 遇见", book.id),
        ChapterInfo(3, "第三章 · 转折", book.id),
        ChapterInfo(4, "终章 · 归途", book.id),
    )

    fun novelContent(book: BookInfo, chapter: ChapterInfo): NovelChapterContent {
        val paragraphs = buildList {
            add("　　${chapter.title}")
            add("　　${book.name}，${book.author} 著。")
            add("　　${book.intro.ifBlank { "夜色像一块缓缓落下的绒布，把整座城市温柔地盖住。" }}")
            add("　　风从窗缝里挤进来，带着一点凉意，也带着一点远方的味道。故事在这里翻开新的一页。")
            add("　　「无论走多远，都不要忘记当初为什么出发。」他把这句话抄在扉页上，然后合上笔记本，转身走进了夜色。")
            add("　　（本章节为演示数据。接入内容源后，将按书源规则抓取真实章节正文。）")
        }
        return NovelChapterContent(chapter.title, paragraphs)
    }

    // ---------- 漫画 ----------
    val comics: List<ComicInfo> = listOf(
        ComicInfo(FALLBACK_SOURCE_ID, "fb_comic_1", "星海拾荒者", "墨白", "https://picsum.photos/seed/comic1/300/400",
            "垃圾星上的少年与一台老式机甲的冒险。"),
        ComicInfo(FALLBACK_SOURCE_ID, "fb_comic_2", "巷口猫仙人", "田螺姑娘", "https://picsum.photos/seed/comic2/300/400",
            "据说巷口的猫能听懂人话，还能实现小愿望。"),
        ComicInfo(FALLBACK_SOURCE_ID, "fb_comic_3", "无限绘卷", "阿柯", "https://picsum.photos/seed/comic3/300/400",
            "画里的世界会随画笔改变，落笔即世界。"),
        ComicInfo(FALLBACK_SOURCE_ID, "fb_comic_4", "昼夜之间", "青山", "https://picsum.photos/seed/comic4/300/400",
            "只在黄昏营业的旧书店与它的客人。"),
    )

    fun comicById(id: String): ComicInfo? = comics.firstOrNull { it.id == id }

    fun comicChapters(comic: ComicInfo): List<ComicChapter> =
        listOf(ComicChapter(0, "全一话", comic.id))

    fun comicPages(comic: ComicInfo): List<String> =
        (1..12).map { "https://picsum.photos/seed/${comic.id}-p$it/800/1200" }

    // ---------- 视频 ----------
    val videos: List<VideoInfo> = listOf(
        VideoInfo(FALLBACK_SOURCE_ID, "fb_video_1", "大雄兔", "https://picsum.photos/seed/video1/480/270",
            "一只大兔子的复仇喜剧，Blender 基金会经典开源短片。", "09:56", "128.5万",
            "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4"),
        VideoInfo(FALLBACK_SOURCE_ID, "fb_video_2", "大象之梦", "https://picsum.photos/seed/video2/480/270",
            "全世界第一部完全使用开源软件制作的动画电影。", "10:53", "96.2万",
            "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4"),
        VideoInfo(FALLBACK_SOURCE_ID, "fb_video_3", "寻龙奇缘", "https://picsum.photos/seed/video3/480/270",
            "盲眼少女西娅踏上拯救巨龙希恩尔的旅程。", "14:48", "210.7万",
            "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4"),
        VideoInfo(FALLBACK_SOURCE_ID, "fb_video_4", "钢铁之泪", "https://picsum.photos/seed/video4/480/270",
            "阿姆斯特丹科幻短片，人类用时间旅行对抗机器人。", "12:14", "156.3万",
            "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4"),
    )

    fun videoById(id: String): VideoInfo? = videos.firstOrNull { it.id == id }

    // ---------- 直播 ----------
    val liveRooms: List<LiveRoomInfo> = listOf(
        LiveRoomInfo(FALLBACK_SOURCE_ID, "fb_live_1", "星野歌姬 · 深夜电台", "https://picsum.photos/seed/live1/480/270",
            "2.4万", "音乐", "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"),
        LiveRoomInfo(FALLBACK_SOURCE_ID, "fb_live_2", "极客游戏实况", "https://picsum.photos/seed/live2/480/270",
            "8.1万", "游戏", "https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_fmp4/master.m3u8"),
        LiveRoomInfo(FALLBACK_SOURCE_ID, "fb_live_3", "寻龙奇缘放映厅", "https://picsum.photos/seed/live4/480/270",
            "15.2万", "影视", "https://bitdash-a.akamaihd.net/content/sintel/hls/playlist.m3u8"),
    )

    fun liveById(id: String): LiveRoomInfo? = liveRooms.firstOrNull { it.id == id }
}
