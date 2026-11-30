package com.luma.core.model.photoset

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class MomentTest {
    @Test
    fun groupsByLocalDateAndBreaksTimestampTiesBySetId() {
        val beforeMidnightInLosAngeles = time("2026-03-01T07:55:00Z")
        val afterMidnightInLosAngeles = time("2026-03-01T08:02:00Z")
        val items = listOf(
            Moment(3, beforeMidnightInLosAngeles, null),
            Moment(7, afterMidnightInLosAngeles, "seven.jpg"),
            Moment(8, afterMidnightInLosAngeles, "eight.jpg"),
        )

        val days = groupMoments(items, ZoneId.of("America/Los_Angeles"))

        assertEquals(listOf(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 2, 28)), days.keys.toList())
        assertEquals(listOf(8L, 7L), days.getValue(LocalDate.of(2026, 3, 1)).map(Moment::setId))
    }

    private fun time(iso: String) = Instant.parse(iso).toEpochMilli()
}
