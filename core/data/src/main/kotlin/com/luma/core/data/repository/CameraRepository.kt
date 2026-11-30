package com.luma.core.data.repository

import com.luma.core.common.LumaResult
import com.luma.core.common.runLuma
import com.luma.core.database.dao.CameraProfileDao
import com.luma.core.model.Limits
import com.luma.core.model.LumaJson
import com.luma.core.model.camera.CameraKind
import com.luma.core.model.camera.CameraProfile
import com.luma.core.model.camera.EffectConfig
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import com.luma.core.common.LumaError
import com.luma.core.common.ensure

class CameraRepository(private val dao: CameraProfileDao) {
    fun observeEnabled(): Flow<List<CameraProfile>> = dao.observeEnabled()
    fun observeAll(): Flow<List<CameraProfile>> = dao.observeAll()
    suspend fun get(id: Long): CameraProfile? = dao.get(id)

    suspend fun setEnabled(id: Long, enabled: Boolean): LumaResult<Unit> = runLuma { dao.setEnabled(id, enabled) }

    /** Unlocking is a local state change for now; a rewarded-ad flow will gate calls to this. */
    suspend fun unlock(id: Long): LumaResult<Unit> = runLuma { dao.unlock(id) }

    suspend fun reorder(orderedIds: List<Long>): LumaResult<Unit> = runLuma { dao.reorder(orderedIds) }

    /**
     * Creates a custom camera derived from [base]. Effect bases keep their parameters; the optional
     * [prompt] is stored for the future AI flow only.
     */
    suspend fun createCustom(name: String, description: String?, base: CameraProfile, prompt: String?): LumaResult<Long> = runLuma {
        val trimmed = name.trim()
        ensure(trimmed.isNotEmpty(), LumaError.NAME_EMPTY)
        ensure(trimmed.length <= Limits.CAMERA_NAME_MAX, LumaError.NAME_TOO_LONG)
        ensure((prompt?.length ?: 0) <= Limits.PROMPT_MAX, LumaError.PROMPT_TOO_LONG)
        ensure(dao.customCount() < Limits.MAX_CUSTOM_CAMERAS, LumaError.CAMERA_LIMIT)
        val config = if (base.kind == CameraKind.EFFECT) {
            LumaJson.encodeToString(EffectConfig.serializer(), EffectConfig.parse(base.configJson))
        } else {
            base.configJson
        }
        dao.insertCustom("custom-${UUID.randomUUID()}", trimmed, description?.trim()?.ifEmpty { null }, base.id, prompt?.trim()?.ifEmpty { null }, config, base.kind)
    }

    suspend fun deleteCustom(profile: CameraProfile) {
        if (profile.isUserCreated) dao.deleteCustom(profile.id)
    }
}
