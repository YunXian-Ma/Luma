package com.luma.feature.gallery

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent

internal fun Context.launchShare(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}
