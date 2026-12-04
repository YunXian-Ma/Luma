package com.luma.core.data.repository

import com.luma.core.common.LumaResult
import com.luma.core.model.camera.CameraProfile
import com.luma.core.workflow.CameraWorkflowMode
import com.luma.core.workflow.parseWorkflow

class CameraPackUnlocker(
    private val installPack: suspend (String) -> LumaResult<Unit>,
    private val markUnlocked: suspend (Long) -> LumaResult<Unit>,
) {
    suspend fun unlock(camera: CameraProfile): LumaResult<Unit> {
        val workflow = parseWorkflow(camera.configJson)
        val requiresPack = workflow == null ||
            workflow.mode != CameraWorkflowMode.AI_CREATIVE ||
            workflow.referenceImageAssetId != null ||
            workflow.promptPackKey != null ||
            workflow.shouldIncludeReferenceImage
        if (!requiresPack) return markUnlocked(camera.id)

        return when (val installResult = installPack(camera.key)) {
            is LumaResult.Err -> installResult
            is LumaResult.Ok -> markUnlocked(camera.id)
        }
    }
}
