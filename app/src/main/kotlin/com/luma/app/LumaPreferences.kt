package com.luma.app

import android.content.Context
import com.luma.core.model.camera.CapturePreferences
import com.luma.core.model.camera.CaptureTimer
import com.luma.core.model.camera.PhotoFraming
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class LumaPreferences(context: Context) {
    private val file = context.getSharedPreferences("luma_preferences", Context.MODE_PRIVATE)
    private val writes = Mutex()
    private val captureOptions = MutableStateFlow(
        CapturePreferences(
            framing = PhotoFraming.fromId(file.getString("photo_framing", null)),
            grid = file.getBoolean("grid", true),
            level = file.getBoolean("level", false),
            timer = CaptureTimer.fromSeconds(file.getInt("timer_seconds", 0)),
        ),
    )
    val capture = captureOptions.asStateFlow()
    private val remoteAiConsentOption = MutableStateFlow(file.getBoolean("remote_ai_consent", false))
    val remoteAiConsent = remoteAiConsentOption.asStateFlow()

    suspend fun updateCapture(update: (CapturePreferences) -> CapturePreferences): Boolean = withContext(Dispatchers.IO) {
        writes.withLock {
            val next = update(captureOptions.value)
            file.edit()
                .putString("photo_framing", next.framing.id)
                .putBoolean("grid", next.grid)
                .putBoolean("level", next.level)
                .putInt("timer_seconds", next.timer.seconds)
                .commit().also { if (it) captureOptions.value = next }
        }
    }

    suspend fun updateRemoteAiConsent(enabled: Boolean): Boolean = withContext(Dispatchers.IO) {
        writes.withLock {
            file.edit().putBoolean("remote_ai_consent", enabled).commit().also {
                if (it) remoteAiConsentOption.value = enabled
            }
        }
    }
}
