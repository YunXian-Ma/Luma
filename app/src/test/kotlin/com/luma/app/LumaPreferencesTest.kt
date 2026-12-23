package com.luma.app

import android.app.Application
import android.content.Context
import com.luma.core.creation.provider.ModelEndpointSettings
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class LumaPreferencesTest {
    private val context get() = RuntimeEnvironment.getApplication()

    private suspend fun LumaPreferences.saveCurrent(settings: ModelEndpointSettings): Boolean {
        val current = imageModelProfiles.value
        return updateImageModelProfiles(current, current.save(current.selectedIndex, settings))
    }

    @Before
    fun clearPreferences() {
        context.getSharedPreferences("luma_preferences", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun imageModelSettingsPersistAcrossPreferenceInstances() = runBlocking {
        val settings = ModelEndpointSettings(" https://images.example/v1/ ", "test-key", "image-model")

        assertTrue(LumaPreferences(context).saveCurrent(settings))

        val restored = requireNotNull(LumaPreferences(context).imageModelProfiles.value.active)
        assertEquals("https://images.example/v1", restored.baseUrl)
        assertEquals("test-key", restored.apiKey)
        assertEquals("image-model", restored.model)
        assertTrue(restored.isConfigured)
    }

    @Test
    fun changingImageEndpointRequiresRemoteAiConsentAgain() = runBlocking {
        val preferences = LumaPreferences(context)
        val original = ModelEndpointSettings("https://first.example/v1", "test-key", "image-model")
        val changed = original.copy(baseUrl = "https://second.example/v1")
        preferences.saveCurrent(original)
        assertTrue(preferences.updateRemoteAiConsent(true))

        assertTrue(preferences.saveCurrent(changed))

        assertFalse(preferences.remoteAiConsent.value)
    }

    @Test
    fun savingUnchangedImageEndpointPreservesRemoteAiConsent() = runBlocking {
        val preferences = LumaPreferences(context)
        val settings = ModelEndpointSettings("https://images.example/v1", "test-key", "image-model")
        preferences.saveCurrent(settings)
        preferences.updateRemoteAiConsent(true)

        preferences.saveCurrent(settings)

        assertTrue(preferences.remoteAiConsent.value)
    }
}
