package com.luma.core.workflow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalStickerWorkflowFactoryTest {
    @Test
    fun layersCapturedPersonOverBackgroundThenAddsOverlaysInRequestedOrder() {
        val workflow = LocalStickerWorkflowFactory.create(backgroundAssetId = 11L, overlayAssetIds = listOf(21L, 22L))
        val assets = workflow.nodes.filterIsInstance<AssetNode>()
        val subject = workflow.nodes.filterIsInstance<SubjectNode>().single()
        val blends = workflow.nodes.filterIsInstance<BlendNode>()

        assertEquals(CameraWorkflowMode.LOCAL_STICKER, workflow.mode)
        assertEquals(listOf(11L, 21L, 22L), assets.map(AssetNode::assetId))
        assertEquals(listOf(PHOTO), subject.inputs)
        assertEquals(listOf(assets[0].id, subject.id), blends[0].inputs)
        assertEquals(listOf(blends[0].id, assets[1].id), blends[1].inputs)
        assertEquals(listOf(blends[1].id, assets[2].id), blends[2].inputs)
        assertEquals(blends.last().id, workflow.output)
    }

    @Test
    fun personOverBackgroundIsOutputWhenThereAreNoOverlays() {
        val workflow = LocalStickerWorkflowFactory.create(backgroundAssetId = 11L, overlayAssetIds = emptyList())
        val assets = workflow.nodes.filterIsInstance<AssetNode>()
        val subject = workflow.nodes.filterIsInstance<SubjectNode>().single()
        val blend = workflow.nodes.filterIsInstance<BlendNode>().single()

        assertEquals(listOf(11L), assets.map(AssetNode::assetId))
        assertEquals(listOf(assets.single().id, subject.id), blend.inputs)
        assertEquals(blend.id, workflow.output)
        assertTrue(WorkflowValidator.validate(workflow, setOf(11L)).isEmpty())
    }
}
