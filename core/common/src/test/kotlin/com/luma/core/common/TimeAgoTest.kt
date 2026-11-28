package com.luma.core.common

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class TimeAgoTest {
    private val zone = ZoneId.of("America/New_York")
    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int) = LocalDateTime.of(y, mo, d, h, mi).atZone(zone).toInstant().toEpochMilli()
    private val now = at(2026, 11, 28, 15, 0)

    @Test
    fun bucketsRecentTimes() {
        assertEquals(TimeAgo.JustNow, timeAgo(now, now - 30_000, zone))
        assertEquals(TimeAgo.Minutes(5), timeAgo(now, now - 5 * 60_000, zone))
        assertEquals(TimeAgo.Hours(3), timeAgo(now, at(2026, 11, 28, 12, 0), zone))
    }

    @Test
    fun usesCalendarDaysForOlderTimes() {
        assertEquals(TimeAgo.Yesterday, timeAgo(now, at(2026, 11, 27, 23, 30), zone))
        assertEquals(TimeAgo.Weekday(DayOfWeek.MONDAY), timeAgo(now, at(2026, 11, 23, 9, 0), zone))
        assertEquals(TimeAgo.Date(LocalDate.of(2026, 11, 2)), timeAgo(now, at(2026, 11, 2, 9, 0), zone))
    }

    @Test
    fun futureTimesCountAsJustNow() {
        assertEquals(TimeAgo.JustNow, timeAgo(now, now + 10_000, zone))
    }
}
