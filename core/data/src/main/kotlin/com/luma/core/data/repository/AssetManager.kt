package com.luma.core.data.repository

import android.graphics.Bitmap
import com.luma.core.common.LumaError
import com.luma.core.common.fail
import com.luma.core.database.dao.CameraAssetDao
import com.luma.core.image.BitmapLoader
import com.luma.core.image.workflow.AssetBitmaps
import com.luma.core.storage.LumaFileStore
import java.io.File
import kotlinx.coroutines.runBlocking

private const val UNUSED_DRAFT_MAX_AGE_MS = 24 * 60 * 60 * 1000L

/** Loads bundled and retained workflow assets and removes files that no longer have database rows. */
class AssetManager(private val dao: CameraAssetDao, private val store: LumaFileStore) : AssetBitmaps {
    /** [AssetBitmaps] is not suspend: the workflow executor calls it from a background thread. */
    override fun load(assetId: Long, maxSide: Int): Bitmap {
        val path = runBlocking { dao.get(assetId) }?.storagePath ?: fail(LumaError.READ_FAILED)
        val file = store.resolve(path)
        if (!file.exists()) fail(LumaError.READ_FAILED)
        return BitmapLoader.load(file, maxSide)
    }

    /** Resolves a generated asset's file, or null when its row no longer exists. */
    suspend fun file(assetId: Long): File? = dao.get(assetId)?.let { store.resolve(it.storagePath) }

    /** Removes camera_asset rows (and files) no draft or saved camera needs any more; see CameraAssetDao.deleteUnused. */
    suspend fun cleanUnused(now: Long = System.currentTimeMillis()) {
        dao.deleteUnused(now - UNUSED_DRAFT_MAX_AGE_MS).forEach(store::delete)
    }
}
