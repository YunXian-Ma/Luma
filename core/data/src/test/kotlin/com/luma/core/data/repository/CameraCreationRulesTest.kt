package com.luma.core.data.repository

import com.luma.core.common.LumaError
import com.luma.core.common.LumaException
import com.luma.core.creation.architect.CameraDesign
import com.luma.core.model.Limits
import com.luma.core.workflow.CameraWorkflow
import com.luma.core.workflow.CameraWorkflowMode
import com.luma.core.workflow.SubjectNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private fun validWorkflow(): CameraWorkflow {
    val subject = SubjectNode(id = "subject")
    return CameraWorkflow(nodes = listOf(subject), output = "subject")
}

private fun design(workflow: CameraWorkflow = validWorkflow()) = CameraDesign("Trial Camera", "A trial camera.", workflow)

class CameraCreationRulesTest {
    @Test
    fun emptyNameRejected() {
        val thrown = assertThrows(LumaException::class.java) {
            CameraCreationRules.validateForSave("   ", design(), emptySet(), customCount = 0)
        }
        assertEquals(LumaError.NAME_EMPTY, thrown.error)
    }

    @Test
    fun nameOverEighteenRejected() {
        val longName = "a".repeat(Limits.CAMERA_NAME_MAX + 1)
        val thrown = assertThrows(LumaException::class.java) {
            CameraCreationRules.validateForSave(longName, design(), emptySet(), customCount = 0)
        }
        assertEquals(LumaError.NAME_TOO_LONG, thrown.error)
    }

    @Test
    fun limitReachedRejected() {
        val thrown = assertThrows(LumaException::class.java) {
            CameraCreationRules.validateForSave("My Camera", design(), emptySet(), customCount = Limits.MAX_CUSTOM_CAMERAS)
        }
        assertEquals(LumaError.CAMERA_LIMIT, thrown.error)
    }

    @Test
    fun invalidWorkflowRejected() {
        val empty = CameraWorkflow(nodes = emptyList(), output = "x")
        val thrown = assertThrows(LumaException::class.java) {
            CameraCreationRules.validateForSave("My Camera", design(empty), emptySet(), customCount = 0)
        }
        assertEquals(LumaError.WORKFLOW_INVALID, thrown.error)
    }

    @Test
    fun validDesignPasses() {
        CameraCreationRules.validateForSave("My Camera", design(), emptySet(), customCount = 0)
    }

    @Test
    fun aiCreativeMayBeSavedWithoutAssetNodesWhenPromptExists() {
        val aiCamera = CameraWorkflow(
            nodes = emptyList(),
            output = "",
            mode = CameraWorkflowMode.AI_CREATIVE,
            generationPrompt = "Soft film portrait with gentle window light",
        )

        val result = runCatching {
            CameraCreationRules.validateForSave("My Camera", design(aiCamera), emptySet(), customCount = 0)
        }

        assertTrue(result.isSuccess)
    }
}
