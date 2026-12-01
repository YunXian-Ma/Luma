package com.luma.core.creation.remote

import com.luma.core.common.LumaError
import com.luma.core.creation.architect.CameraArchitect
import com.luma.core.creation.architect.CreationEvent
import com.luma.core.creation.architect.CreationRequest
import com.luma.core.creation.architect.CreationText
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ConsentAwareCameraArchitectTest {
    @Test
    fun consentOffFailsWithoutCallingRemoteArchitect() = runBlocking {
        val remote = TestArchitect()
        val architect = ConsentAwareCameraArchitect(remote) { false }

        val events = architect.design(CreationRequest("portrait style", "en")).toList()

        assertEquals(CreationEvent.Failed(LumaError.AI_CONSENT_REQUIRED), events.single())
        assertEquals(0, remote.calls)
    }

    @Test
    fun missingRemoteArchitectFailsEvenIfConsentIsEnabled() = runBlocking {
        val architect = ConsentAwareCameraArchitect(remote = null) { true }

        val events = architect.design(CreationRequest("portrait style", "en")).toList()

        assertEquals(CreationEvent.Failed(LumaError.AI_NOT_CONFIGURED), events.single())
    }

    @Test
    fun consentOnDelegatesToConfiguredRemoteArchitect() = runBlocking {
        val remote = TestArchitect()
        val architect = ConsentAwareCameraArchitect(remote) { true }

        val events = architect.design(CreationRequest("portrait style", "en")).toList()

        assertEquals(1, remote.calls)
        assertEquals(CreationEvent.Thinking(CreationText.Literal("remote")), events.single())
    }

    private class TestArchitect : CameraArchitect {
        var calls = 0

        override fun design(request: CreationRequest): Flow<CreationEvent> {
            calls++
            return flowOf(CreationEvent.Thinking(CreationText.Literal("remote")))
        }
    }
}
