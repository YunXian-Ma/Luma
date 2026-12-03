package com.luma.core.creation.provider

import android.graphics.Bitmap
import com.luma.core.common.LumaError
import com.luma.core.common.LumaException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Test

class SettingsBackedImageModelClientTest {
    @Test
    fun usesCurrentSettingsForEachRequestAndClosesEachClient() = runBlocking {
        var currentSettings = ModelEndpointSettings("https://first.example/v1", "first-key", "first-model")
        val usedBaseUrls = mutableListOf<String>()
        var closedClients = 0
        val generationFailure = IllegalStateException("Expected test failure")
        val client = SettingsBackedImageModelClient(
            currentSettings = { currentSettings },
            clientFactory = { settings ->
                usedBaseUrls += settings.baseUrl
                object : ImageModelClient {
                    override suspend fun generate(request: ImageGenerationRequest): Bitmap = throw generationFailure
                    override fun close() {
                        closedClients++
                    }
                }
            },
        )
        val request = ImageGenerationRequest("prompt", 64, 64)

        assertSame(generationFailure, runCatching { client.generate(request) }.exceptionOrNull())
        currentSettings = ModelEndpointSettings("https://second.example/v1", "second-key", "second-model")
        assertSame(generationFailure, runCatching { client.generate(request) }.exceptionOrNull())

        assertEquals(listOf("https://first.example/v1", "https://second.example/v1"), usedBaseUrls)
        assertEquals(2, closedClients)
    }

    @Test
    fun rejectsMissingEndpointWithoutCreatingAClient() = runBlocking {
        var factoryCalled = false
        val client = SettingsBackedImageModelClient(
            currentSettings = { ModelEndpointSettings("", "", "") },
            clientFactory = {
                factoryCalled = true
                error("Unconfigured endpoints must not create a client")
            },
        )

        val error = org.junit.Assert.assertThrows(LumaException::class.java) {
            runBlocking { client.generate(ImageGenerationRequest("prompt", 64, 64)) }
        }

        assertEquals(LumaError.AI_SERVICE_FAILED, error.error)
        assertFalse(factoryCalled)
    }
}
