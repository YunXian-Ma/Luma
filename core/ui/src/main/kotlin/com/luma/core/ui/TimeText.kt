package com.luma.core.ui

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.luma.core.common.TimeAgo
import com.luma.core.common.timeAgo
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JavaTextStyle

/** Short relative time like "now", "2h", "Mon" or "Nov 2" in the active language. */
@Composable
fun timeAgoLabel(thenMs: Long): String {
    val locale = LocalConfiguration.current.locales[0]
    return when (val t = timeAgo(System.currentTimeMillis(), thenMs)) {
        TimeAgo.JustNow -> stringResource(R.string.time_now)
        is TimeAgo.Minutes -> stringResource(R.string.time_minutes, t.count)
        is TimeAgo.Hours -> stringResource(R.string.time_hours, t.count)
        TimeAgo.Yesterday -> stringResource(R.string.time_yesterday)
        is TimeAgo.Weekday -> t.day.getDisplayName(JavaTextStyle.SHORT, locale)
        is TimeAgo.Date -> DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMd"), locale).format(t.date)
    }
}
