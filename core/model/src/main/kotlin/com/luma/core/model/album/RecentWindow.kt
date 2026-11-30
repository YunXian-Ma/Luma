package com.luma.core.model.album

/** The "Recent" album: sets with activity in the last [DAYS] days. */
object RecentWindow {
    const val DAYS = 7
    private const val DAY_MS = 86_400_000L

    fun cutoff(nowMs: Long): Long = nowMs - DAYS * DAY_MS

    fun contains(nowMs: Long, activityMs: Long): Boolean = activityMs >= cutoff(nowMs)
}
