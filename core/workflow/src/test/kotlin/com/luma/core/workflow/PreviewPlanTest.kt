package com.luma.core.workflow

import com.luma.core.model.camera.EffectConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewPlanTest {
    @Test
    fun gradeComesFromFirstGradeNode() {
        val first = EffectConfig.forPreset("vintage-film")
        val second = EffectConfig.forPreset("bw-cinema")
        val workflow = CameraWorkflow(
            nodes = listOf(
                GradeNode(id = "g1", inputs = listOf(PHOTO), effect = first),
                GradeNode(id = "g2", inputs = listOf("g1"), effect = second),
            ),
            output = "g2",
        )

        assertEquals(first, workflow.previewPlan().grade)
    }

    @Test
    fun noGradeMeansIdentity() {
        val workflow = CameraWorkflow(nodes = listOf(SubjectNode(id = "subject")), output = "subject")

        assertEquals(EffectConfig.Identity, workflow.previewPlan().grade)
    }

    @Test
    fun onlyCanvasPlacedAssetBlendsBecomeOverlays() {
        val workflow = CameraWorkflow(
            nodes = listOf(
                AssetNode(id = "bg", assetId = 7L),
                BlendNode(
                    id = "canvasBlend",
                    inputs = listOf(PHOTO, "bg"),
                    placement = Placement.CANVAS,
                    anchorX = 0.3f,
                    anchorY = 0.4f,
                    scale = 1.2f,
                    rotationDeg = 5f,
                    opacity = 0.9f,
                ),
            ),
            output = "canvasBlend",
        )

        val overlays = workflow.previewPlan().overlays

        assertEquals(listOf(PreviewOverlay(assetId = 7L, anchorX = 0.3f, anchorY = 0.4f, scale = 1.2f, rotationDeg = 5f, opacity = 0.9f)), overlays)
    }

    @Test
    fun subjectPlacedBlendsAreNotOverlays() {
        val workflow = CameraWorkflow(
            nodes = listOf(
                SubjectNode(id = "subject"),
                AssetNode(id = "deco", assetId = 2L),
                BlendNode(id = "subjectBlend", inputs = listOf("subject", "deco"), placement = Placement.SUBJECT),
            ),
            output = "subjectBlend",
        )

        assertTrue(workflow.previewPlan().overlays.isEmpty())
    }
}
