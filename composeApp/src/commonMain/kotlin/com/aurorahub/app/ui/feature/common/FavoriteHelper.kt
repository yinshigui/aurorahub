package com.aurorahub.app.ui.feature.common

import com.aurorahub.app.core.data.model.MediaHistoryItem
import kotlin.time.Clock

/**
 * 收藏条目的统一构造与匹配规则（M3/R08）。
 *
 * LocalStore 以 (kind, id, sourceId) 三元组去重，详情页收藏按钮与「我的-收藏」共用此规则。
 */
fun favoriteItem(
    kind: MediaHistoryItem.Kind,
    sourceId: String,
    id: String,
    name: String,
    cover: String,
    detailRoute: String,
): MediaHistoryItem = MediaHistoryItem(
    kind = kind,
    sourceId = sourceId,
    id = id,
    name = name,
    cover = cover,
    detailRoute = detailRoute,
    timestamp = Clock.System.now().toEpochMilliseconds(),
)

/** 判断当前条目是否已收藏。 */
fun isFavorite(
    favorites: List<MediaHistoryItem>,
    kind: MediaHistoryItem.Kind,
    sourceId: String,
    id: String,
): Boolean = favorites.any { it.kind == kind && it.sourceId == sourceId && it.id == id }
