package com.luma.app

import android.content.Context
import com.luma.core.creation.provider.ImageModelProfiles
import com.luma.core.creation.provider.ModelEndpointSettings
import com.luma.core.model.camera.CapturePreferences
import com.luma.core.model.camera.CaptureTimer
import com.luma.core.model.camera.PhotoFraming
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 基于 `SharedPreferences` 的应用偏好设置存储，通过 `Mutex` 保证并发写入串行化，
 * 并以只读 `StateFlow` 对外暴露拍摄选项、云端 AI 授权状态及自定义图像模型端点配置。
 */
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
    /** 当前拍摄偏好设置流（画幅、网格、水平仪、倒计时）。 */
    val capture = captureOptions.asStateFlow()
    private val profiles = MutableStateFlow(loadProfiles())
    val imageModelProfiles = profiles.asStateFlow()
    private val remoteAiConsentOption = MutableStateFlow(
        profiles.value.active?.isConfigured == true && file.getBoolean("remote_ai_consent", false),
    )
    /** 用户是否已明确同意启用远程 AI 生图服务。 */
    val remoteAiConsent = remoteAiConsentOption.asStateFlow()
    private fun loadProfiles(): ImageModelProfiles {
        file.getString("image_model_profiles", null)?.let { json ->
            return runCatching { ImageModelProfiles.decode(json) }.getOrDefault(ImageModelProfiles())
        }
        val legacy = ModelEndpointSettings(
            baseUrl = file.getString("image_model_base_url", "").orEmpty(),
            apiKey = file.getString("image_model_api_key", "").orEmpty(),
            model = file.getString("image_model_name", "").orEmpty(),
        ).normalized()
        return if (legacy.isConfigured) ImageModelProfiles(listOf(legacy), 0) else ImageModelProfiles()
    }

    /** 以原子方式更新拍摄偏好并同步刷新 [capture] 状态流。 */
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

    /** 持久化更新远程 AI 隐私授权状态。 */
    suspend fun updateRemoteAiConsent(enabled: Boolean): Boolean {
        val target = profiles.value.active
        return withContext(Dispatchers.IO) {
            writes.withLock {
                if (enabled && (target?.isConfigured != true || target != profiles.value.active)) return@withLock false
                file.edit().putBoolean("remote_ai_consent", enabled).commit().also {
                    if (it) remoteAiConsentOption.value = enabled
                }
            }
        }
    }

    /** 同一次提交写入所有服务和选中位置。编辑备用项或重命名当前服务时保留授权。 */
    suspend fun updateImageModelProfiles(
        previous: ImageModelProfiles,
        next: ImageModelProfiles,
    ): Boolean = withContext(Dispatchers.IO) {
        writes.withLock {
            if (previous != profiles.value || next.entries.any { !it.isConfigured }) return@withLock false
            if (next.selectedIndex != null && next.active == null) return@withLock false
            val changed = previous.active?.copy(label = "") != next.active?.copy(label = "")
            val editor = file.edit()
                .putString("image_model_profiles", next.encode())
                .remove("image_model_base_url")
                .remove("image_model_api_key")
                .remove("image_model_name")
            if (changed) editor.putBoolean("remote_ai_consent", false)
            editor.commit().also { saved ->
                if (saved) {
                    if (changed) remoteAiConsentOption.value = false
                    profiles.value = next
                }
            }
        }
    }
}
