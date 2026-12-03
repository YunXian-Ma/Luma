package com.luma.app

import android.app.Application
import android.content.res.Configuration
import com.luma.core.model.camera.CameraKind
import com.luma.core.model.camera.CameraLabel
import com.luma.core.model.camera.CameraProfile
import com.luma.core.ui.localizedDescription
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
class CameraLabelLocalizationTest {
    private val labels = CameraLabel.parseAll(
        """{"zh":{"name":"AI 悬赏通缉","description":"因偷光甜甜圈被全城通缉"},"en":{"name":"AI Wanted Poster","description":"Wanted for stealing all the donuts"}}""",
    )

    @Test
    fun recordLabelsFollowTheUiLanguage() {
        val camera = camera(labels)

        assertEquals("AI 悬赏通缉", camera.localizedName(contextFor(Locale.SIMPLIFIED_CHINESE)))
        assertEquals("Wanted for stealing all the donuts", camera.localizedDescription(contextFor(Locale.ENGLISH)))
    }

    @Test
    fun unknownLanguageFallsBackToEnglishThenToTheStoredName() {
        assertEquals("AI Wanted Poster", camera(labels).localizedName(contextFor(Locale.FRENCH)))
        assertEquals("stored fallback", camera(emptyMap()).localizedName(contextFor(Locale.FRENCH)))
    }

    private fun contextFor(locale: Locale) = RuntimeEnvironment.getApplication().let { base ->
        base.createConfigurationContext(Configuration(base.resources.configuration).apply { setLocale(locale) })
    }

    private fun camera(labels: Map<String, CameraLabel>) = CameraProfile(
        id = 15,
        key = "ai-wanted-poster",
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
        labels = labels,
    )
}
