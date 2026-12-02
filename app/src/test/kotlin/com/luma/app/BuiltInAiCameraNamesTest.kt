package com.luma.app

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import com.luma.core.model.camera.BuiltInCameraKey
import com.luma.core.model.camera.CameraKind
import com.luma.core.model.camera.CameraProfile
import com.luma.core.ui.localizedName
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class BuiltInAiCameraNamesTest {
    @Test
    fun chineseAiCameraNamesMatchTheirReferenceStyles() {
        assertEquals(
            listOf("AI 霓虹都市", "AI 暗黑幻想", "AI 方块世界"),
            localizedAiNames(Locale.SIMPLIFIED_CHINESE),
        )
    }

    @Test
    fun englishAiCameraNamesMatchTheirReferenceStyles() {
        assertEquals(
            listOf("AI Neon City", "AI Dark Fantasy", "AI Voxel World"),
            localizedAiNames(Locale.ENGLISH),
        )
    }

    private fun localizedAiNames(locale: Locale): List<String> {
        val base = RuntimeEnvironment.getApplication()
        val configuration = Configuration(base.resources.configuration).apply { setLocale(locale) }
        val context = base.createConfigurationContext(configuration)
        return listOf(
            BuiltInCameraKey.AI_SUMMER_CARTOON,
            BuiltInCameraKey.AI_SAKURA_CITY,
            BuiltInCameraKey.AI_TROPICAL_ISLAND,
        ).map { key -> camera(key).localizedName(context) }
    }

    private fun camera(key: String) = CameraProfile(
        id = 0,
        key = key,
        isUserCreated = false,
        kind = CameraKind.AI,
        name = "stored fallback",
        description = null,
        baseProfileId = null,
        prompt = null,
        configJson = "{}",
        sortOrder = 0,
        isEnabled = false,
        isUnlocked = false,
    )
}
