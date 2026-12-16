package com.luma.core.data.repository

import com.luma.core.common.LumaError
import com.luma.core.common.LumaResult
import com.luma.core.common.ensure
import com.luma.core.common.runLuma
import com.luma.core.database.dao.AlbumDao
import com.luma.core.model.Limits
import com.luma.core.model.album.AlbumSummary
import kotlinx.coroutines.flow.Flow

/** 用户相簿仓库：负责自定义相簿的创建、重命名、删除及照片集归属迁移，并校验相簿名称合法性。 */
class AlbumRepository(private val dao: AlbumDao) {
    /** 持续观察相簿摘要列表（含每个相簿内的照片集数量与封面）。 */
    fun observeSummaries(): Flow<List<AlbumSummary>> = dao.observeSummaries()

    /** 校验名称并创建用户自定义相簿，返回新相簿 ID。 */
    suspend fun create(name: String): LumaResult<Long> = runLuma { dao.insertUser(validName(name)) }

    /** 重命名指定相簿。 */
    suspend fun rename(albumId: Long, name: String): LumaResult<Unit> = runLuma { dao.rename(albumId, validName(name)) }

    /** 删除用户自定义相簿（其中的照片集将被移回默认位置）。 */
    suspend fun delete(albumId: Long): LumaResult<Unit> = runLuma { dao.deleteUser(albumId) }

    /** 将一组照片集移动到目标相簿（传 null 表示移出相簿）。 */
    suspend fun moveSets(setIds: Set<Long>, albumId: Long?): LumaResult<Unit> =
        runLuma { ensure(dao.moveSets(setIds, albumId), LumaError.ALBUM_NOT_FOUND) }

    /** 去除首尾空白并校验相簿名称非空且不超过最大长度限制。 */
    private fun validName(name: String): String {
        val trimmed = name.trim()
        ensure(trimmed.isNotEmpty(), LumaError.NAME_EMPTY)
        ensure(trimmed.length <= Limits.ALBUM_NAME_MAX, LumaError.NAME_TOO_LONG)
        return trimmed
    }
}
