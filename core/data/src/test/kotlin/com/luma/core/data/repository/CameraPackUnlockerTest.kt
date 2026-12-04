package com.luma.core.data.repository

import com.luma.core.common.LumaError
import com.luma.core.common.LumaResult
import com.luma.core.model.camera.CameraKind
import com.luma.core.model.camera.CameraProfile
import com.luma.core.workflow.CameraWorkflow
import com.luma.core.workflow.CameraWorkflowMode
import com.luma.core.workflow.toConfigJson
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class CameraPackUnlockerTest {
    @Test
    fun installsPackBeforePersistingUnlock() = runBlocking {
        val events = mutableListOf<String>()
        val unlocker = CameraPackUnlocker(
            installPack = { key ->
                events += "install:$key"
                LumaResult.Ok(Unit)
            },
            markUnlocked = { id ->
                events += "unlock:$id"
                LumaResult.Ok(Unit)
            },
        )

        val result = unlocker.unlock(aiCamera())

        assertEquals(LumaResult.Ok(Unit), result)
        assertEquals(listOf("install:ai-neon-city", "unlock:6"), events)
    }

    @Test
    fun doesNotUnlockCameraWhenPackageInstallationFails() = runBlocking {
        val events = mutableListOf<String>()
        val installFailure = LumaResult.Err(LumaError.ASSET_FAILED)
        val unlocker = CameraPackUnlocker(
            installPack = { key ->
                events += "install:$key"
                installFailure
            },
            markUnlocked = { id ->
                events += "unlock:$id"
                LumaResult.Ok(Unit)
            },
        )

        val result = unlocker.unlock(aiCamera())

        assertEquals(installFailure, result)
        assertEquals(listOf("install:ai-neon-city"), events)
    }

    @Test
    fun unlocksInlineAiWorkflowWithoutInstallingAResourcePack() = runBlocking {
        val events = mutableListOf<String>()
        val unlocker = CameraPackUnlocker(
            installPack = { key ->
                events += "install:$key"
                LumaResult.Ok(Unit)
            },
            markUnlocked = { id ->
                events += "unlock:$id"
                LumaResult.Ok(Unit)
            },
        )
        val workflow = CameraWorkflow(
            nodes = emptyList(),
            output = "",
            mode = CameraWorkflowMode.AI_CREATIVE,
            generationPrompt = "make a playful portrait",
            includeReferenceImage = false,
        )

        val result = unlocker.unlock(aiCamera().copy(configJson = workflow.toConfigJson()))

        assertEquals(LumaResult.Ok(Unit), result)
        assertEquals(listOf("unlock:6"), events)
    }

    @Test
    fun installsPromptOnlyPackWithoutReferenceImageBeforeUnlocking() = runBlocking {
        val events = mutableListOf<String>()
        val unlocker = CameraPackUnlocker(
            installPack = { key ->
                events += "install:$key"
                LumaResult.Ok(Unit)
            },
            markUnlocked = { id ->
                events += "unlock:$id"
                LumaResult.Ok(Unit)
            },
        )
        val workflow = CameraWorkflow(
            nodes = emptyList(),
            output = "",
            mode = CameraWorkflowMode.AI_CREATIVE,
            promptPackKey = "ai-meme-loop-20",
            includeReferenceImage = false,
        )

        val result = unlocker.unlock(
            aiCamera().copy(
                id = 20,
                key = "ai-meme-loop-20",
                configJson = workflow.toConfigJson(),
            ),
        )

        assertEquals(LumaResult.Ok(Unit), result)
        assertEquals(listOf("install:ai-meme-loop-20", "unlock:20"), events)
    }

    private fun aiCamera() = CameraProfile(
        id = 6,
        key = "ai-neon-city",
        isUserCreated = false,
        kind = CameraKind.AI,
        name = "AI Summer",
        description = null,
        prompt = null,
        configJson = "{}",
        sortOrder = 50,
        isEnabled = false,
        isUnlocked = false,
    )
}
