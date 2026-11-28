package com.luma.core.model.album

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecentWindowTest {
    private val day = 86_400_000L
    private val now = 10_000_000_000L

    @Test
    fun windowIsSevenDays() = assertEquals(now - 7 * day, RecentWindow.cutoff(now))

    @Test
    fun exactlySevenDaysAgoIsStillRecent() = assertTrue(RecentWindow.contains(now, now - 7 * day))

    @Test
    fun oneMillisecondOlderIsNot() = assertFalse(RecentWindow.contains(now, now - 7 * day - 1))

    @Test
    fun futureActivityIsRecent() = assertTrue(RecentWindow.contains(now, now + 5))
}
