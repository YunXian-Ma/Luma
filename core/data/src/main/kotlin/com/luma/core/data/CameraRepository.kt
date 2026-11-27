package com.luma.core.data

import com.luma.core.common.LumaResult
import com.luma.core.common.runLuma
import com.luma.core.database.CameraProfileDao
import com.luma.core.model.CameraKind
import com.luma.core.model.CameraProfile
import com.luma.core.model.EffectConfig
import com.luma.core.model.Limits
import com.luma.core.model.LumaJson
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class CameraRepository(private val dao: CameraProfileDao) {
    fun observeEnabled(): Flow<List<CameraProfile>> = dao.observeEnabled()
    suspend fun get(id: Long): CameraProfile? = dao.get(id)

    /**
     * Creates a custom camera derived from [base]. Effect bases keep their parameters; the optional
     * [prompt] is stored for the future AI flow only.
     */
    suspend fun createCustom(name: String, description: String?, base: CameraProfile, prompt: String?): LumaResult<Long> = runLuma {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "请输入相机名称" }
        require(trimmed.length <= Limits.CAMERA_NAME_MAX) { "名称最多 ${Limits.CAMERA_NAME_MAX} 个字" }
        require((prompt?.length ?: 0) <= Limits.PROMPT_MAX) { "描述最多 ${Limits.PROMPT_MAX} 个字" }
        check(dao.customCount() < Limits.MAX_CUSTOM_CAMERAS) { "最多创建 ${Limits.MAX_CUSTOM_CAMERAS} 个自定义相机" }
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
