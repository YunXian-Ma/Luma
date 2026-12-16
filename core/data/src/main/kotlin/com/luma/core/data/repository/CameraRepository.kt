package com.luma.core.data.repository

import com.luma.core.common.LumaResult
import com.luma.core.common.runLuma
import com.luma.core.database.dao.CameraProfileDao
import com.luma.core.model.camera.CameraCategory
import com.luma.core.model.camera.CameraProfile
import kotlinx.coroutines.flow.Flow

/** 相机预设仓库：管理相机分类、启用状态、解锁状态与自定义排序。 */
class CameraRepository(private val dao: CameraProfileDao) {
    /** 持续观察所有相机分类。 */
    fun observeCategories(): Flow<List<CameraCategory>> = dao.observeCategories()

    /** 持续观察当前已启用的相机预设列表（按用户排序）。 */
    fun observeEnabled(): Flow<List<CameraProfile>> = dao.observeEnabled()

    /** 持续观察全部相机预设（含未启用与未解锁）。 */
    fun observeAll(): Flow<List<CameraProfile>> = dao.observeAll()

    /** 按 ID 查询单个相机预设。 */
    suspend fun get(id: Long): CameraProfile? = dao.get(id)

    /** 切换指定相机的启用状态。 */
    suspend fun setEnabled(id: Long, enabled: Boolean): LumaResult<Unit> = runLuma { dao.setEnabled(id, enabled) }

    /** 解锁相机预设（当前为纯本地状态变更；后续将由激励流程控制调用）。 */
    suspend fun unlock(id: Long): LumaResult<Unit> = runLuma { dao.unlock(id) }

    /** 按传入 ID 列表顺序持久化相机预设的排列顺序。 */
    suspend fun reorder(orderedIds: List<Long>): LumaResult<Unit> = runLuma { dao.reorder(orderedIds) }
}
