package com.luma.core.data.processor

import android.graphics.Bitmap
import com.luma.core.common.LumaError
import com.luma.core.common.fail
import com.luma.core.image.workflow.WorkflowEngine
import com.luma.core.workflow.CameraWorkflow
import com.luma.core.workflow.CameraWorkflowMode

/** Renders LOCAL_STICKER on device and AI_CREATIVE through the configured image model. */
class WorkflowCaptureRenderer(
    private val localEngine: WorkflowEngine,
    private val remoteRenderer: WorkflowImageRenderer?,
    private val remoteProcessingEnabled: () -> Boolean,
) {
    /** Checks remote prerequisites before the caller loads a captured photo for rendering. */
    fun requireAvailable(workflow: CameraWorkflow) {
        if (workflow.mode == CameraWorkflowMode.LOCAL_STICKER) return
        if (remoteRenderer == null) fail(LumaError.AI_NOT_CONFIGURED)
        if (!remoteProcessingEnabled()) fail(LumaError.AI_CONSENT_REQUIRED)
    }

    suspend fun render(source: Bitmap, workflow: CameraWorkflow): Bitmap {
        if (workflow.mode == CameraWorkflowMode.LOCAL_STICKER) {
            return localEngine.render(source, workflow)
        }
        requireAvailable(workflow)
        val renderer = remoteRenderer ?: fail(LumaError.AI_NOT_CONFIGURED)
        return renderer.render(source, workflow)
    }
}
