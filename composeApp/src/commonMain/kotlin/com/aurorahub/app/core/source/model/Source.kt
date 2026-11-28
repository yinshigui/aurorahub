package com.aurorahub.app.core.source.model

import kotlinx.serialization.Serializable

/**
 * 内容源模型 —— 类 legado 书源的简化版。
 * 一个源可声明小说/漫画/视频/直播中任意几类内容的抓取规则；
 * 规则语法见 core.source.rule.RuleEngine。
 */
@Serializable
data class ContentSource(
    val id: String,
    val name: String,
    val baseUrl: String,
    val charset: String = "UTF-8",
    val enabled: Boolean = true,
    /** 合规/授权标注（M3/R09）：内置源明确标注「演示用途」，自定义源由维护者填写授权说明。 */
    val complianceNote: String = "",
    val novel: NovelSource? = null,
    val comic: ComicSource? = null,
    val video: VideoSource? = null,
    val live: LiveSource? = null,
)

/** 通用列表项规则集：list 选出节点，其余字段在节点上下文内求值 */
@Serializable
data class RuleSet(
    val list: String,
    val name: String? = null,
    val author: String? = null,
    val cover: String? = null,
    val intro: String? = null,
    val detailUrl: String? = null,
    /** 额外信息一：小说/漫画=状态，视频=时长，直播=在线人数 */
    val extra1: String? = null,
    /** 额外信息二：视频=播放量 */
    val extra2: String? = null,
    /** 视频源可直接给播放地址（data 源免二跳） */
    val playUrl: String? = null,
)

/** 一个分类分组：分类名 + 列表页地址 + 条目规则 */
@Serializable
data class ExploreGroup(
    val name: String,
    val url: String,
    val rules: RuleSet,
)

@Serializable
data class SearchRules(
    /** 支持 {{key}} 关键字、{{page}} 页码 占位 */
    val urlTemplate: String,
    val rules: RuleSet,
    /** 站点无搜索接口时：抓取列表页后按关键字客户端过滤 */
    val clientFilter: Boolean = false,
)

@Serializable
data class NovelSource(
    val explores: List<ExploreGroup> = emptyList(),
    val search: SearchRules? = null,
    /** 详情页规则；为空则直接使用列表项缓存 */
    val detail: NovelDetailRules? = null,
    val content: NovelContentRules? = null,
)

@Serializable
data class NovelDetailRules(
    val name: String? = null,
    val author: String? = null,
    val cover: String? = null,
    val intro: String? = null,
    val status: String? = null,
)

/**
 * 小说正文规则。
 * tocList 为空时视为"单章节"，直接以详情页作为正文页。
 */
@Serializable
data class NovelContentRules(
    /** 详情页内指向目录页的链接规则，可空表示详情页即目录页 */
    val tocHref: String? = null,
    val tocList: String? = null,
    val tocName: String? = null,
    val tocHrefRule: String? = null,
    val contentList: String,
    val nextContentPage: String? = null,
)

@Serializable
data class ComicSource(
    val explores: List<ExploreGroup> = emptyList(),
    val search: SearchRules? = null,
    val detail: ComicDetailRules? = null,
    val chapters: ChapterListRules? = null,
    val pages: PageRules? = null,
)

@Serializable
data class ComicDetailRules(
    val name: String? = null,
    val author: String? = null,
    val cover: String? = null,
    val intro: String? = null,
)

/** 章节/目录列表规则（小说目录与漫画章节共用） */
@Serializable
data class ChapterListRules(
    val tocHref: String? = null,
    val list: String? = null,
    val name: String? = null,
    val href: String? = null,
)

@Serializable
data class PageRules(
    /** 每个图片地址一条规则；返回列表即页图 */
    val list: String,
    val nextPage: String? = null,
)

@Serializable
data class VideoSource(
    val explores: List<ExploreGroup> = emptyList(),
    val search: SearchRules? = null,
    val detail: VideoDetailRules? = null,
)

@Serializable
data class VideoDetailRules(
    val name: String? = null,
    val cover: String? = null,
    val intro: String? = null,
    val playUrl: String? = null,
)

@Serializable
data class LiveSource(
    val explores: List<ExploreGroup> = emptyList(),
    val search: SearchRules? = null,
    val room: LiveRoomRules? = null,
)

@Serializable
data class LiveRoomRules(
    val name: String? = null,
    val cover: String? = null,
    val viewers: String? = null,
    val category: String? = null,
    val streamUrl: String? = null,
)
