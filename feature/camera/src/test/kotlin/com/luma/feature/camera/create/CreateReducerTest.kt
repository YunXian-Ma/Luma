package com.luma.feature.camera.create

import com.luma.core.creation.architect.CameraDesign
import com.luma.core.creation.architect.CreationEvent
import com.luma.core.workflow.CameraWorkflow
import com.luma.core.workflow.CameraWorkflowMode
import com.luma.core.workflow.GradeNode
import com.luma.core.workflow.PHOTO
import org.junit.Assert.assertEquals
import org.junit.Test

class CreateReducerTest {
    @Test
    fun aiCreativeFinalTransitionsToReadyToSaveWithoutTrial() {
        val design = CameraDesign(
            "Beach Dream",
            "Warm coastal portraits",
            CameraWorkflow(
                nodes = emptyList(),
                output = "",
                mode = CameraWorkflowMode.AI_CREATIVE,
                generationPrompt = "Soft beach sunset light",
            ),
        )

        val state = CreateReducer.onEvent(CreateState(stage = Stage.WORKING), CreationEvent.Final(design))

        assertEquals("READY_TO_SAVE", state.stage.name)
        assertEquals(design, state.design)
    }

    @Test
    fun localStickerFinalRetainsLocalPreviewStage() {
        val design = CameraDesign(
            "Lake Sticker",
            "A person over a lake background",
            CameraWorkflow(
                nodes = listOf(GradeNode("grade", listOf(PHOTO), com.luma.core.model.camera.EffectConfig.Identity)),
                output = "grade",
                mode = CameraWorkflowMode.LOCAL_STICKER,
            ),
        )

        val state = CreateReducer.onEvent(CreateState(stage = Stage.WORKING), CreationEvent.Final(design))

        assertEquals(Stage.PREVIEW, state.stage)
        assertEquals(design, state.design)
    }
}
