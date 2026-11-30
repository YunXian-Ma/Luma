package com.luma.core.common

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Language-neutral "how long ago" bucket; the UI turns it into short text like "2h" or "Mon". */
sealed interface TimeAgo {
    data object JustNow : TimeAgo
    data class Minutes(val count: Int) : TimeAgo
    data class Hours(val count: Int) : TimeAgo
    data object Yesterday : TimeAgo
    data class Weekday(val day: DayOfWeek) : TimeAgo
    data class Date(val date: LocalDate) : TimeAgo
}

fun timeAgo(nowMs: Long, thenMs: Long, zone: ZoneId = ZoneId.systemDefault()): TimeAgo {
    val diff = (nowMs - thenMs).coerceAtLeast(0)
    if (diff < 60_000) return TimeAgo.JustNow
    if (diff < 3_600_000) return TimeAgo.Minutes((diff / 60_000).toInt())
    val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
    val day = Instant.ofEpochMilli(thenMs).atZone(zone).toLocalDate()
    return when {
        day == today -> TimeAgo.Hours((diff / 3_600_000).toInt())
        day == today.minusDays(1) -> TimeAgo.Yesterday
        day.isAfter(today.minusDays(7)) -> TimeAgo.Weekday(day.dayOfWeek)
        else -> TimeAgo.Date(day)
    }
}
