package com.luma.core.data.repository

import com.luma.core.common.LumaResult
import com.luma.core.model.camera.CameraProfile
import com.luma.core.workflow.CameraWorkflowMode
import com.luma.core.workflow.parseWorkflow

/** 相机资源包解锁器：在解锁相机前先判断是否需要下载/安装关联的资源包（贴纸、参考图或提示词包）。 */
class CameraPackUnlocker(
    private val installPack: suspend (String) -> LumaResult<Unit>,
    private val markUnlocked: suspend (Long) -> LumaResult<Unit>,
) {
    /** 解锁指定相机：若其依赖外部资源包则先执行安装，安装成功后再更新数据库解锁状态。 */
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
