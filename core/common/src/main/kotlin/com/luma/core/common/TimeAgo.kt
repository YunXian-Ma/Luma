package com.luma.core.common

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** 与语言无关的相对时间分桶模型；UI 层负责将其映射为如 "2h" 或 "周一" 的简短本地化文本。 */
sealed interface TimeAgo {
    /** 1 分钟以内（刚刚）。 */
    data object JustNow : TimeAgo
    /** 1 小时以内的分钟数。 */
    data class Minutes(val count: Int) : TimeAgo
    /** 当天内的小时数。 */
    data class Hours(val count: Int) : TimeAgo
    /** 昨天。 */
    data object Yesterday : TimeAgo
    /** 近 7 天内的星期几。 */
    data class Weekday(val day: DayOfWeek) : TimeAgo
    /** 更早的具体日期。 */
    data class Date(val date: LocalDate) : TimeAgo
}

/** 根据当前时间戳 [nowMs] 与目标时间戳 [thenMs] 计算对应的 [TimeAgo] 分桶。 */
fun timeAgo(nowMs: Long, thenMs: Long, zone: ZoneId = ZoneId.systemDefault()): TimeAgo {
    val diff = (nowMs - thenMs).coerceAtLeast(0)
    if (diff < 60_000) return TimeAgo.JustNow
    if (diff < 3_600_000) return TimeAgo.Minutes((diff / 60_000).toInt())
    // 超过 1 小时后按自然日判断今天、昨天或一周内
    val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
    val day = Instant.ofEpochMilli(thenMs).atZone(zone).toLocalDate()
    return when {
        day == today -> TimeAgo.Hours((diff / 3_600_000).toInt())
        day == today.minusDays(1) -> TimeAgo.Yesterday
        day.isAfter(today.minusDays(7)) -> TimeAgo.Weekday(day.dayOfWeek)
        else -> TimeAgo.Date(day)
    }
}
