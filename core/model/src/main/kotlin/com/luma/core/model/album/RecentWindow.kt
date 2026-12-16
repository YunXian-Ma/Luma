package com.luma.core.model.album

/**
 * “最近”相册的时间窗口定义：包含最近 [DAYS] 天内有活动的 PhotoSet。
 */
object RecentWindow {
    /** 最近相册覆盖的天数。 */
    const val DAYS = 7
    // 一天的毫秒数，用于基于 UTC 纪元毫秒时间戳计算时间窗口。
    private const val DAY_MS = 86_400_000L

    /** 计算给定当前时间 [nowMs] 对应的最近窗口起始截止时间戳（毫秒）。 */
    fun cutoff(nowMs: Long): Long = nowMs - DAYS * DAY_MS

    /** 判断某次活动时间戳 [activityMs] 是否落在 [nowMs] 的最近窗口内。 */
    fun contains(nowMs: Long, activityMs: Long): Boolean = activityMs >= cutoff(nowMs)
}
