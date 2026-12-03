package com.luma.core.data.repository

import com.luma.core.common.LumaResult
import com.luma.core.model.camera.CameraProfile

class CameraPackUnlocker(
    private val installPack: suspend (String) -> LumaResult<Unit>,
    private val markUnlocked: suspend (Long) -> LumaResult<Unit>,
) {
    suspend fun unlock(camera: CameraProfile): LumaResult<Unit> =
        when (val installResult = installPack(camera.key)) {
            is LumaResult.Err -> installResult
            is LumaResult.Ok -> markUnlocked(camera.id)
        }
}
