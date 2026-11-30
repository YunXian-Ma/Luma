package com.luma.core.creation.tools

import android.graphics.Bitmap
import com.luma.core.model.camera.AssetKind

data class GeneratedAsset(val id: Long, val kind: AssetKind, val width: Int, val height: Int, val description: String)

/** Keeps generated assets; assets belong to a draft until a camera is saved. */
interface AssetStore {
    suspend fun save(bitmap: Bitmap, spec: AssetSpec, adapterKey: String, draftKey: String): GeneratedAsset
    suspend fun list(draftKey: String): List<GeneratedAsset>
}
