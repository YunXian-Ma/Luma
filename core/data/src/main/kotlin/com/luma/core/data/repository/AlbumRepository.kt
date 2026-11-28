package com.luma.core.data.repository

import com.luma.core.common.LumaError
import com.luma.core.common.LumaResult
import com.luma.core.common.ensure
import com.luma.core.common.runLuma
import com.luma.core.database.dao.AlbumDao
import com.luma.core.model.Limits
import com.luma.core.model.album.Album
import com.luma.core.model.album.AlbumSummary
import kotlinx.coroutines.flow.Flow

class AlbumRepository(private val dao: AlbumDao) {
    fun observeAlbums(): Flow<List<Album>> = dao.observeAlbums()
    fun observeSummaries(): Flow<List<AlbumSummary>> = dao.observeSummaries()
    suspend fun create(name: String): LumaResult<Long> = runLuma { dao.insertUser(validName(name)) }
    suspend fun rename(albumId: Long, name: String): LumaResult<Unit> = runLuma { dao.rename(albumId, validName(name)) }
    suspend fun delete(albumId: Long): LumaResult<Unit> = runLuma { dao.deleteUser(albumId) }
    suspend fun moveSets(setIds: Set<Long>, albumId: Long?): LumaResult<Unit> = runLuma { dao.moveSets(setIds, albumId) }
    suspend fun addSet(albumId: Long, setId: Long) = dao.addSet(albumId, setId)
    suspend fun removeSet(albumId: Long, setId: Long) = dao.removeSet(albumId, setId)

    private fun validName(name: String): String {
        val trimmed = name.trim()
        ensure(trimmed.isNotEmpty(), LumaError.NAME_EMPTY)
        ensure(trimmed.length <= Limits.ALBUM_NAME_MAX, LumaError.NAME_TOO_LONG)
        return trimmed
    }
}
