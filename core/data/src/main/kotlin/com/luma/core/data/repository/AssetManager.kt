package com.luma.core.data.repository

import android.graphics.Bitmap
import com.luma.core.common.LumaError
import com.luma.core.common.fail
import com.luma.core.creation.tools.AssetSpec
import com.luma.core.creation.tools.AssetStore
import com.luma.core.creation.tools.GeneratedAsset
import com.luma.core.database.dao.CameraAssetDao
import com.luma.core.image.BitmapLoader
import com.luma.core.image.workflow.AssetBitmaps
import com.luma.core.model.camera.CameraAsset
import com.luma.core.storage.LumaFileStore
import com.luma.core.storage.StoreDir
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

private const val UNUSED_DRAFT_MAX_AGE_MS = 24 * 60 * 60 * 1000L

/** Keeps camera_asset rows and their files in sync: generation (AssetStore), compositing (AssetBitmaps) and cleanup. */
class AssetManager(private val dao: CameraAssetDao, private val store: LumaFileStore) : AssetStore, AssetBitmaps {
    override suspend fun save(bitmap: Bitmap, spec: AssetSpec, adapterKey: String, draftKey: String): GeneratedAsset {
        return withContext(Dispatchers.IO) {
            val (relativePath, file) = store.newFile(StoreDir.ASSETS, "png")
            BitmapLoader.savePng(bitmap, file)
            val id = dao.insert(draftKey, spec.kind, relativePath, spec.width, spec.height, spec.description, adapterKey)
            GeneratedAsset(id, spec.kind, spec.width, spec.height, spec.description)
        }
    }

    override suspend fun list(draftKey: String): List<GeneratedAsset> =
        dao.listForDraft(draftKey).map { it.toGeneratedAsset() }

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

private fun CameraAsset.toGeneratedAsset() = GeneratedAsset(id, kind, width, height, description)
