package com.luma.core.data.repository

import com.luma.core.common.LumaError
import com.luma.core.common.LumaResult
import com.luma.core.common.ensure
import com.luma.core.common.fail
import com.luma.core.common.runLuma
import com.luma.core.creation.architect.CameraDesign
import com.luma.core.database.dao.CameraAssetDao
import com.luma.core.database.dao.CameraProfileDao
import com.luma.core.model.Limits
import com.luma.core.model.camera.BuiltInCameraKey
import com.luma.core.model.camera.CameraKind
import com.luma.core.workflow.WorkflowValidator
import com.luma.core.workflow.toConfigJson
import java.util.UUID

/** Pure save-time checks for a [CameraDesign]: never touches the database. */
object CameraCreationRules {
    fun validateForSave(name: String, design: CameraDesign, draftAssetIds: Set<Long>, customCount: Int) {
        val trimmed = name.trim()
        ensure(trimmed.isNotEmpty(), LumaError.NAME_EMPTY)
        ensure(trimmed.length <= Limits.CAMERA_NAME_MAX, LumaError.NAME_TOO_LONG)
        ensure(customCount < Limits.MAX_CUSTOM_CAMERAS, LumaError.CAMERA_LIMIT)
        WorkflowValidator.requireValid(design.workflow, draftAssetIds)
    }
}

/** Saves a designed workflow camera as a `camera_profile` row and attaches its draft's assets to it. */
class CameraCreationRepository(private val cameraDao: CameraProfileDao, private val assetDao: CameraAssetDao) {
    suspend fun save(name: String, design: CameraDesign, userText: String, draftKey: String): LumaResult<Long> = runLuma {
        val trimmed = name.trim()
        val draftAssetIds = assetDao.listForDraft(draftKey).map { it.id }.toSet()
        CameraCreationRules.validateForSave(trimmed, design, draftAssetIds, cameraDao.customCount())
        val native = cameraDao.getByKey(BuiltInCameraKey.NATIVE) ?: fail(LumaError.UNKNOWN)
        val id = cameraDao.insertCustom(
            key = "custom-${UUID.randomUUID()}",
            name = trimmed,
            description = design.description,
            base = native.id,
            prompt = userText.take(Limits.PROMPT_MAX),
            configJson = design.workflow.toConfigJson(),
            kind = CameraKind.AI,
        )
        if (assetDao.attachDraft(draftKey, id) < draftAssetIds.size) {
            cameraDao.deleteCustom(id)
            fail(LumaError.ASSET_FAILED)
        }
        id
    }
}
