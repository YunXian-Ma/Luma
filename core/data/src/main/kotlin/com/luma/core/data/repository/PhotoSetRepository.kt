package com.luma.core.data.repository

import com.luma.core.database.dao.CreativeWorkDao
import com.luma.core.database.dao.PhotoSetDao
import com.luma.core.model.album.AlbumRef
import com.luma.core.model.media.MediaAsset
import com.luma.core.model.photoset.PhotoSetItem
import com.luma.core.model.photoset.PhotoSetSummary
import com.luma.core.storage.LumaFileStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

/** 照片集（胶卷组）仓库：负责照片集摘要、组内条目查询及级联删除与已读状态维护。 */
class PhotoSetRepository(
    private val sets: PhotoSetDao,
    private val works: CreativeWorkDao,
    private val store: LumaFileStore,
) {
    /** 持续观察指定相簿下的照片集摘要列表。 */
    fun observeSummaries(ids: List<Long>): Flow<Map<Long, PhotoSetSummary>> = sets.observeSummaries(ids)

    fun observeMembership(ref: AlbumRef) = sets.observeMembership(ref)

    /** 持续观察指定照片集内的全部条目（原图与衍生作品）。 */
    fun observeItems(setId: Long): Flow<List<PhotoSetItem>> = sets.observeItems(setId)

    /** 持续观察“时刻/动态”维度的照片集流。 */
    fun observeMoments() = sets.observeMoments()

    /**
     * 批量删除整个照片集（含原图、创作产物及磁盘文件）。单个集合删除失败不会中断其余集合；
     * 返回删除失败的集合数量。即使调用方协程被取消也会运行至完成以保证数据一致性。
     */
    suspend fun deleteSets(ids: Set<Long>): Int = withContext(Dispatchers.IO + NonCancellable) {
        var failed = 0
        ids.forEach { id ->
            try {
                removeFiles(sets.deleteSet(id))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed++
            }
        }
        failed
    }

    /** 为每个选中的照片集提取一张封面媒体用于分享，无封面的照片集将被跳过。 */
    suspend fun coversForShare(ids: Set<Long>): List<MediaAsset> = sets.coverAssets(ids)

    /** 删除照片集中的单个条目；删除原图时仍保留基于该原图生成的全部创作产物。 */
    suspend fun deleteItem(item: PhotoSetItem) = withContext(Dispatchers.IO) {
        val gone = when (item) {
            is PhotoSetItem.Original -> listOfNotNull(sets.deleteOriginal(item.photoSetId))
            is PhotoSetItem.Creation -> works.delete(item.work.work.id)
        }
        removeFiles(gone)
    }

    /** 删除单个指定照片集及其关联的全部磁盘文件。 */
    suspend fun deleteSet(setId: Long) = withContext(Dispatchers.IO) { removeFiles(sets.deleteSet(setId)) }

    /** 若条目是未读的创作产物，将其标记为已查看。 */
    suspend fun markViewed(item: PhotoSetItem) {
        if (item is PhotoSetItem.Creation && item.work.isUnseen) works.markViewed(item.work.work.id)
    }

    /** 从本地存储删除媒体资产的原文件及缩略图文件。 */
    private fun removeFiles(assets: List<MediaAsset>) = assets.forEach {
        store.delete(it.storagePath)
        store.delete(it.thumbnailPath)
    }
}
