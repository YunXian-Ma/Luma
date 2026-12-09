package com.luma.app

import android.content.Context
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
    private val remoteAiConsentOption = MutableStateFlow(file.getBoolean("remote_ai_consent", false))
    /** 用户是否已明确同意启用远程 AI 生图服务。 */
    val remoteAiConsent = remoteAiConsentOption.asStateFlow()
    private val imageModelSettingsOption = MutableStateFlow(
        ModelEndpointSettings(
            baseUrl = file.getString("image_model_base_url", "").orEmpty(),
            apiKey = file.getString("image_model_api_key", "").orEmpty(),
            model = file.getString("image_model_name", "").orEmpty(),
        ),
    )
    /** 当前配置的远程图像模型服务端点信息（Base URL、API Key、模型名）。 */
    val imageModelSettings = imageModelSettingsOption.asStateFlow()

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
    suspend fun updateRemoteAiConsent(enabled: Boolean): Boolean = withContext(Dispatchers.IO) {
        writes.withLock {
            file.edit().putBoolean("remote_ai_consent", enabled).commit().also {
                if (it) remoteAiConsentOption.value = enabled
            }
        }
    }

    /**
     * 校验并保存远程图像模型端点设置。
     * 若配置项非全空但仍不完整则拒绝保存；当配置发生变化时会自动重置远程 AI 授权，要求用户重新确认。
     */
    suspend fun updateImageModelSettings(settings: ModelEndpointSettings): Boolean = withContext(Dispatchers.IO) {
        val next = settings.copy(
            baseUrl = settings.baseUrl.trim().trimEnd('/'),
            apiKey = settings.apiKey.trim(),
            model = settings.model.trim(),
        )
        val hasAnyValue = next.baseUrl.isNotEmpty() || next.apiKey.isNotEmpty() || next.model.isNotEmpty()
        if (hasAnyValue && !next.isConfigured) return@withContext false

        writes.withLock {
            val changed = next != imageModelSettingsOption.value
            val editor = file.edit()
                .putString("image_model_base_url", next.baseUrl)
                .putString("image_model_api_key", next.apiKey)
                .putString("image_model_name", next.model)
            // 模型或端点变更后重置授权，避免将图像发送到未经用户再次确认的新服务地址
            if (changed) editor.putBoolean("remote_ai_consent", false)
            editor.commit().also { saved ->
                if (saved) {
                    if (changed) remoteAiConsentOption.value = false
                    imageModelSettingsOption.value = next
                }
            }
        }
    }
}
