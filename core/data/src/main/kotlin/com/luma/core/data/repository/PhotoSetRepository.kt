package com.luma.core.data.repository

import com.luma.core.database.dao.CreativeWorkDao
import com.luma.core.database.dao.PhotoSetDao
import com.luma.core.model.media.MediaAsset
import com.luma.core.model.photoset.PhotoSetItem
import com.luma.core.model.photoset.PhotoSetSummary
import com.luma.core.storage.LumaFileStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class PhotoSetRepository(
    private val sets: PhotoSetDao,
    private val works: CreativeWorkDao,
    private val store: LumaFileStore,
) {
    fun observeSummaries(albumId: Long?): Flow<List<PhotoSetSummary>> = sets.observeSummaries(albumId)
    fun observeItems(setId: Long): Flow<List<PhotoSetItem>> = sets.observeItems(setId)

    /** Deletes one item; deleting the original keeps everything made from it. */
    suspend fun deleteItem(item: PhotoSetItem) = withContext(Dispatchers.IO) {
        val gone = when (item) {
            is PhotoSetItem.Original -> listOfNotNull(sets.deleteOriginal(item.photoSetId))
            is PhotoSetItem.Creation -> works.delete(item.work.work.id)
        }
        removeFiles(gone)
    }

    suspend fun deleteSet(setId: Long) = withContext(Dispatchers.IO) { removeFiles(sets.deleteSet(setId)) }

    suspend fun markViewed(item: PhotoSetItem) {
        if (item is PhotoSetItem.Creation && item.work.isUnseen) works.markViewed(item.work.work.id)
    }

    private fun removeFiles(assets: List<MediaAsset>) = assets.forEach {
        store.delete(it.storagePath)
        store.delete(it.thumbnailPath)
    }
}
