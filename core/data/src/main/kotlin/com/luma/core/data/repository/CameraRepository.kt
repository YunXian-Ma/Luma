package com.luma.core.data.repository

import com.luma.core.common.LumaResult
import com.luma.core.common.runLuma
import com.luma.core.database.dao.CameraProfileDao
import com.luma.core.model.camera.CameraCategory
import com.luma.core.model.camera.CameraProfile
import kotlinx.coroutines.flow.Flow

class CameraRepository(private val dao: CameraProfileDao) {
    fun observeCategories(): Flow<List<CameraCategory>> = dao.observeCategories()
    fun observeEnabled(): Flow<List<CameraProfile>> = dao.observeEnabled()
    fun observeAll(): Flow<List<CameraProfile>> = dao.observeAll()
    suspend fun get(id: Long): CameraProfile? = dao.get(id)

    suspend fun setEnabled(id: Long, enabled: Boolean): LumaResult<Unit> = runLuma { dao.setEnabled(id, enabled) }

    /** Unlocking is a local state change for now; a rewarded-ad flow will gate calls to this. */
    suspend fun unlock(id: Long): LumaResult<Unit> = runLuma { dao.unlock(id) }

    suspend fun reorder(orderedIds: List<Long>): LumaResult<Unit> = runLuma { dao.reorder(orderedIds) }
}
