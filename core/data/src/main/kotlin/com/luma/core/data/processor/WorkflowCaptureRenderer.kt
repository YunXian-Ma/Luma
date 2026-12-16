package com.luma.core.data.processor

import android.graphics.Bitmap
import com.luma.core.common.LumaError
import com.luma.core.common.fail
import com.luma.core.image.workflow.WorkflowEngine
import com.luma.core.workflow.CameraWorkflow
import com.luma.core.workflow.CameraWorkflowMode

/** 工作流拍摄渲染分发器：在端侧运行 LOCAL_STICKER，并通过已配置的图像模型运行 AI_CREATIVE。 */
class WorkflowCaptureRenderer(
    private val localEngine: WorkflowEngine,
    private val remoteRenderer: WorkflowImageRenderer?,
    private val remoteProcessingEnabled: () -> Boolean,
) {
    /** 在调用方加载拍摄大图之前预先校验远程 AI 渲染的前置条件（模型配置与用户授权）。 */
    fun requireAvailable(workflow: CameraWorkflow) {
        if (workflow.mode == CameraWorkflowMode.LOCAL_STICKER) return
        if (remoteRenderer == null) fail(LumaError.AI_NOT_CONFIGURED)
        if (!remoteProcessingEnabled()) fail(LumaError.AI_CONSENT_REQUIRED)
    }

    /** 根据工作流模式路由到本地合成引擎或远程 AI 渲染器。 */
    suspend fun render(source: Bitmap, workflow: CameraWorkflow): Bitmap {
        if (workflow.mode == CameraWorkflowMode.LOCAL_STICKER) {
            return localEngine.render(source, workflow)
        }
        requireAvailable(workflow)
        val renderer = remoteRenderer ?: fail(LumaError.AI_NOT_CONFIGURED)
        return renderer.render(source, workflow)
    }
}
