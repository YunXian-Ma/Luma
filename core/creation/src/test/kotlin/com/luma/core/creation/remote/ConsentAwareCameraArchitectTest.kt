package com.luma.core.creation.remote

import com.luma.core.common.LumaError
import com.luma.core.creation.architect.CameraArchitect
import com.luma.core.creation.architect.CreationEvent
import com.luma.core.creation.architect.CreationRequest
import com.luma.core.creation.architect.CreationText
import com.luma.core.creation.tools.ToolContext
import com.luma.core.creation.tools.ToolDispatcher
import com.luma.core.creation.tools.ToolRegistry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ConsentAwareCameraArchitectTest {
    @Test
    fun usesLocalArchitectWhileRemoteConsentIsDisabled() = runBlocking {
        val local = TestArchitect()
        val remote = TestArchitect()
        val architect = ConsentAwareCameraArchitect(local, remote) { false }

        architect.design(request, dispatcher, context).toList()

        assertEquals(1, local.calls)
        assertEquals(0, remote.calls)
    }

    @Test
    fun failsExplicitlyWhenConsentIsEnabledWithoutRemoteConfiguration() = runBlocking {
        val local = TestArchitect()
        val architect = ConsentAwareCameraArchitect(local, remote = null) { true }

        val events = architect.design(request, dispatcher, context).toList()

        assertEquals(CreationEvent.Failed(LumaError.AI_SERVICE_FAILED), events.single())
        assertEquals(0, local.calls)
    }

    private class TestArchitect : CameraArchitect {
        var calls = 0
        override fun design(request: CreationRequest, dispatcher: ToolDispatcher, context: ToolContext): Flow<CreationEvent> {
            calls++
            return flowOf(CreationEvent.Thinking(CreationText.Literal("local")))
        }
    }

    private companion object {
        val request = CreationRequest("style", "en")
        val dispatcher = ToolDispatcher(ToolRegistry(emptyList()))
        val context = ToolContext("draft")
    }
}
