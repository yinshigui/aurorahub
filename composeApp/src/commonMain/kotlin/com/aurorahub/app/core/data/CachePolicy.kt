package com.aurorahub.app.core.data

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/**
 * 缓存参数集中配置（对应 PRD Q7 建议默认值）。
 *
 * - [DEFAULT_TTL]：列表/目录/页图等内存缓存的默认存活时间，5 分钟后强制失效重抓；
 * - [DEFAULT_MAX_ENTRIES]：单个缓存实例的容量上限，超出后按 LRU 淘汰最久未访问的键；
 * - [MIN_MAX_ENTRIES]：容量下限，避免调用方传入 0 或负数导致缓存完全不可用。
 *
 * 这些值只影响仓储层内存缓存；LocalStore 的历史记录 200 条上限与其相互独立。
 */
object CachePolicy {

    /** 默认 TTL：5 分钟（PRD Q7）。 */
    val DEFAULT_TTL: Duration = 5.minutes

    /** 单缓存默认容量：200 条（PRD Q7）。 */
    const val DEFAULT_MAX_ENTRIES: Int = 200

    /** 容量下限，构造 [TtlCache] 时会把更小的输入收敛到该值。 */
    const val MIN_MAX_ENTRIES: Int = 1
}
