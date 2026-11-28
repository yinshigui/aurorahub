package com.aurorahub.app.core.store

import kotlinx.serialization.Serializable

/**
 * 本地存储 schema 常量（R11）。
 *
 * v1：历史版本，文件直接存放裸 JSON 数组/对象（M1–M3 已落盘的数据）。
 * v2：版本化包装 [StoredPayload]，读写均带版本号；v1 读取时自动迁移到 v2。
 */
const val LEGACY_SCHEMA_VERSION: Int = 1

/** 当前写入版本；大于此值的数据拒绝加载，避免未知结构造成崩溃。 */
const val SCHEMA_VERSION: Int = 2

/** 带版本号的落盘包装；`data` 为各业务文件的实际载荷。 */
@Serializable
data class StoredPayload<T>(
    val version: Int = SCHEMA_VERSION,
    val data: T,
)

/** 读取前的轻量探针：只解析 version，兼容未知字段与裸 JSON（version 缺失）。 */
@Serializable
data class VersionProbe(
    val version: Int? = null,
)
