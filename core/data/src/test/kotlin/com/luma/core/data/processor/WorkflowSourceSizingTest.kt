package com.luma.core.data.processor

import com.luma.core.workflow.CameraWorkflowMode
import org.junit.Assert.assertEquals
import org.junit.Test

class WorkflowSourceSizingTest {
    @Test
    fun localStickerKeepsTheOriginalLongestSideForRendering() {
        assertEquals(6000, workflowSourceMaxSide(CameraWorkflowMode.LOCAL_STICKER, 6000, 4000))
    }

    @Test
    fun localStickerUsesAnUnboundedDecodeWhenSourceDimensionsAreUnknown() {
        assertEquals(Int.MAX_VALUE, workflowSourceMaxSide(CameraWorkflowMode.LOCAL_STICKER, null, null))
    }

    @Test
    fun remoteAiWorkflowsKeepTheirExistingDecodeLimit() {
        assertEquals(2048, workflowSourceMaxSide(CameraWorkflowMode.AI_CREATIVE, 6000, 4000))
    }
}
