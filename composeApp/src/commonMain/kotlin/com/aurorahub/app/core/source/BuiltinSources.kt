package com.aurorahub.app.core.source

import com.aurorahub.app.core.source.model.ChapterListRules
import com.aurorahub.app.core.source.model.ComicDetailRules
import com.aurorahub.app.core.source.model.ComicSource
import com.aurorahub.app.core.source.model.ContentSource
import com.aurorahub.app.core.source.model.ExploreGroup
import com.aurorahub.app.core.source.model.LiveRoomRules
import com.aurorahub.app.core.source.model.LiveSource
import com.aurorahub.app.core.source.model.NovelContentRules
import com.aurorahub.app.core.source.model.NovelDetailRules
import com.aurorahub.app.core.source.model.NovelSource
import com.aurorahub.app.core.source.model.PageRules
import com.aurorahub.app.core.source.model.RuleSet
import com.aurorahub.app.core.source.model.SearchRules
import com.aurorahub.app.core.source.model.VideoSource

/**
 * 内置演示源：
 *  1. 金句书阁 —— HTML 规则解析（quotes.toscrape.com，作者页为书籍详情，引文为章节正文）
 *  2. JSON书苑 —— JSONPath 规则解析（dummyjson.com/quotes）
 *  3. 书封画廊 —— 漫画规则解析（books.toscrape.com，封面图池作为漫画页）
 *  4. 示例影库 —— data: JSON 视频源（gtv 公共示例视频，零网络依赖解析）
 *  5. 星光直播 —— data: JSON 直播源（真实公共 HLS 测试流）
 */
object BuiltinSources {

    // ---------- 1. 金句书阁（HTML 规则） ----------
    private val quotesRules = RuleSet(
        list = "css:div.quote",
        name = "class.quote@tag.span@text##[“”]####",
        author = "class.quote@tag.small@text",
        intro = "class.quote@tag.span@text",
        detailUrl = "class.quote@tag.a@href",
    )

    private val novelQuotes = ContentSource(
        id = "builtin_novel_quotes",
        name = "金句书阁 · HTML",
        baseUrl = "http://quotes.toscrape.com",
        complianceNote = "演示用途：toScrape 教学站点，仅用于规则解析演示，请勿用于商业内容分发",
        novel = NovelSource(
            explores = listOf(
                ExploreGroup("名家名言", "http://quotes.toscrape.com/", quotesRules),
                ExploreGroup("励志", "http://quotes.toscrape.com/tag/inspirational/", quotesRules),
                ExploreGroup("人生", "http://quotes.toscrape.com/tag/life/", quotesRules),
                ExploreGroup("书籍", "http://quotes.toscrape.com/tag/books/", quotesRules),
            ),
            search = SearchRules(
                urlTemplate = "http://quotes.toscrape.com/tag/{{key}}/",
                rules = quotesRules,
            ),
            detail = NovelDetailRules(
                name = "class.author-title@text",
                author = "class.author-born-date@text",
                intro = "class.author-description@text",
            ),
            content = NovelContentRules(
                tocList = "css:div.quote",
                tocName = "css:span.text@text##[“”]####",
                tocHrefRule = "{{baseUrl}}",
                contentList = "css:span.text@text",
                nextContentPage = "css:li.next@tag.a@href",
            ),
        ),
    )

    // ---------- 2. JSON书苑（JSONPath 规则） ----------
    private val dummyRules = RuleSet(
        list = "$.quotes[*]",
        name = "$.author",
        intro = "$.quote",
        detailUrl = "https://dummyjson.com/quotes/{{$.id}}",
    )

    private val novelDummyJson = ContentSource(
        id = "builtin_novel_dummyjson",
        name = "JSON书苑 · API",
        baseUrl = "https://dummyjson.com",
        complianceNote = "演示用途：公开测试 API，数据版权归原作者所有",
        novel = NovelSource(
            explores = listOf(
                ExploreGroup("语录精选", "https://dummyjson.com/quotes?limit=24", dummyRules),
            ),
            search = SearchRules(
                urlTemplate = "https://dummyjson.com/quotes/search?q={{key}}",
                rules = dummyRules,
            ),
            detail = NovelDetailRules(
                name = "$.author",
                intro = "$.quote",
            ),
            content = NovelContentRules(
                contentList = "$.quote",
            ),
        ),
    )

    // ---------- 3. 书封画廊（漫画） ----------
    private val comicRules = RuleSet(
        list = "css:article.product_pod",
        name = "class.product_pod@tag.h3@tag.a@attr.title",
        cover = "class.product_pod@tag.img@src",
        author = "class.product_pod@css:p.instock@text",
        detailUrl = "class.product_pod@tag.h3@tag.a@href",
    )

    private val comicBooks = ContentSource(
        id = "builtin_comic_books",
        name = "书封画廊 · 漫画",
        baseUrl = "http://books.toscrape.com",
        complianceNote = "演示用途：toScrape 教学站点，封面仅作占位图演示",
        comic = ComicSource(
            explores = listOf(
                ExploreGroup("全部图书", "http://books.toscrape.com/", comicRules),
                ExploreGroup("小说", "http://books.toscrape.com/catalogue/category/books/fiction_19/index.html", comicRules),
                ExploreGroup("旅行", "http://books.toscrape.com/catalogue/category/books/travel_2/index.html", comicRules),
            ),
            search = SearchRules(
                urlTemplate = "http://books.toscrape.com/catalogue/page-{{page}}.html",
                rules = comicRules,
                clientFilter = true,
            ),
            detail = ComicDetailRules(
                name = "css:div.product_main h1@text",
                intro = "css:#product_description ~ p@text",
            ),
            chapters = ChapterListRules(), // 单章：章节数 1，内容页即源站列表页
            pages = PageRules(list = "css:div.image_container img@src"),
        ),
    )

    // ---------- 4. 示例影库（data: JSON 视频） ----------
    private val videoJson = """
        {"videos":[
          {"id":1,"name":"大雄兔","intro":"一只大兔子的复仇喜剧，Blender 基金会经典开源短片。","duration":"09:56","views":"128.5万","url":"https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4","cover":"https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/BigBuckBunny.jpg"},
          {"id":2,"name":"大象之梦","intro":"全世界第一部完全使用开源软件制作的动画电影。","duration":"10:53","views":"96.2万","url":"https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4","cover":"https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/ElephantsDream.jpg"},
          {"id":3,"name":"寻龙奇缘","intro":"盲眼少女西娅踏上拯救巨龙希恩尔的旅程。","duration":"14:48","views":"210.7万","url":"https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4","cover":"https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/Sintel.jpg"},
          {"id":4,"name":"钢铁之泪","intro":"阿姆斯特丹科幻短片，人类用时间旅行对抗机器人。","duration":"12:14","views":"156.3万","url":"https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4","cover":"https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/TearsOfSteel.jpg"},
          {"id":5,"name":"燃情时刻","intro":"火光冲天的刺激瞬间合集。","duration":"00:15","views":"42.1万","url":"https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4","cover":"https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/ForBiggerBlazes.jpg"},
          {"id":6,"name":"绝地逃亡","intro":"高潮迭起的逃脱名场面。","duration":"00:15","views":"51.8万","url":"https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4","cover":"https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/ForBiggerEscapes.jpg"},
          {"id":7,"name":"欢乐时光","intro":"全家一起看更开心的短片。","duration":"00:15","views":"33.9万","url":"https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerFun.mp4","cover":"https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/ForBiggerFun.jpg"},
          {"id":8,"name":"兜风之旅","intro":"坐稳了，一起兜风去。","duration":"00:15","views":"28.4万","url":"https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerJoyrides.mp4","cover":"https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/ForBiggerJoyrides.jpg"},
          {"id":9,"name":"斯巴鲁越野实测","intro":"街头与泥地全路况试驾体验。","duration":"09:54","views":"19.6万","url":"https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/SubaruOutbackOnStreetAndDirt.mp4","cover":"https://picsum.photos/seed/subaru/480/270"},
          {"id":10,"name":"狂飙车队","intro":"燃烧轮胎，一路狂飙。","duration":"00:47","views":"22.3万","url":"https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/WeAreGoingOnBullrun.mp4","cover":"https://picsum.photos/seed/bullrun/480/270"}
        ]}
    """.trimIndent().replace("\n", "")

    private val videoRules = RuleSet(
        list = "$.videos[*]",
        name = "$.name",
        cover = "$.cover",
        intro = "$.intro",
        extra1 = "$.duration",
        extra2 = "$.views",
        playUrl = "$.url",
        detailUrl = "$.url",
    )

    private val videoGtv = ContentSource(
        id = "builtin_video_gtv",
        name = "示例影库",
        baseUrl = "https://commondatastorage.googleapis.com",
        complianceNote = "演示用途：Google 公共示例视频，版权归各出品方所有",
        video = VideoSource(
            explores = listOf(
                ExploreGroup("全部影片", "data:application/json,$videoJson", videoRules),
                ExploreGroup("开源短片", "data:application/json,$videoJson", videoRules),
            ),
            search = SearchRules(
                urlTemplate = "data:application/json,$videoJson",
                rules = videoRules,
                clientFilter = true,
            ),
        ),
    )

    // ---------- 5. 星光直播（data: JSON + 真实 HLS） ----------
    private val liveJson = """
        {"rooms":[
          {"id":1,"name":"星野歌姬 · 深夜电台","category":"音乐","viewers":"2.4万","cover":"https://picsum.photos/seed/live1/480/270","streamUrl":"https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"},
          {"id":2,"name":"极客游戏实况","category":"游戏","viewers":"8.1万","cover":"https://picsum.photos/seed/live2/480/270","streamUrl":"https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_fmp4/master.m3u8"},
          {"id":3,"name":"山间小屋慢直播","category":"生活","viewers":"5600","cover":"https://picsum.photos/seed/live3/480/270","streamUrl":"https://test-streams.mux.dev/pts_shift/master.m3u8"},
          {"id":4,"name":"寻龙奇缘放映厅","category":"影视","viewers":"15.2万","cover":"https://picsum.photos/seed/live4/480/270","streamUrl":"https://bitdash-a.akamaihd.net/content/sintel/hls/playlist.m3u8"},
          {"id":5,"name":"城市夜景随拍","category":"生活","viewers":"3200","cover":"https://picsum.photos/seed/live5/480/270","streamUrl":"https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"},
          {"id":6,"name":"篮球公园 · 街球对决","category":"体育","viewers":"6.7万","cover":"https://picsum.photos/seed/live6/480/270","streamUrl":"https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_fmp4/master.m3u8"},
          {"id":7,"name":"深夜读书会","category":"知识","viewers":"890","cover":"https://picsum.photos/seed/live7/480/270","streamUrl":"https://test-streams.mux.dev/pts_shift/master.m3u8"},
          {"id":8,"name":"厨艺大赏 · 家常菜","category":"美食","viewers":"1.2万","cover":"https://picsum.photos/seed/live8/480/270","streamUrl":"https://bitdash-a.akamaihd.net/content/sintel/hls/playlist.m3u8"}
        ]}
    """.trimIndent().replace("\n", "")

    private val liveRules = RuleSet(
        list = "$.rooms[*]",
        name = "$.name",
        cover = "$.cover",
        intro = "$.category",
        extra1 = "$.viewers",
        playUrl = "$.streamUrl",
        detailUrl = "$.streamUrl",
    )

    private val liveStar = ContentSource(
        id = "builtin_live_star",
        name = "星光直播",
        baseUrl = "https://test-streams.mux.dev",
        complianceNote = "演示用途：公共 HLS 测试流，不代表真实直播内容",
        live = LiveSource(
            explores = listOf(
                ExploreGroup("热门直播", "data:application/json,$liveJson", liveRules),
                ExploreGroup("全部主播", "data:application/json,$liveJson", liveRules),
            ),
            search = SearchRules(
                urlTemplate = "data:application/json,$liveJson",
                rules = liveRules,
                clientFilter = true,
            ),
            room = LiveRoomRules(streamUrl = "$.streamUrl"),
        ),
    )

    val all: List<ContentSource> = listOf(novelQuotes, novelDummyJson, comicBooks, videoGtv, liveStar)
}
