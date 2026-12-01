package com.luma.core.data.repository

import android.net.Uri
import com.luma.core.common.LumaError
import com.luma.core.common.ensure
import com.luma.core.creation.tools.AssetSpec
import com.luma.core.creation.tools.AssetStore
import com.luma.core.creation.tools.GeneratedAsset
import com.luma.core.image.BitmapLoader
import com.luma.core.image.TransparentStickerValidator
import com.luma.core.model.camera.AssetKind
import com.luma.core.storage.LumaFileStore
import com.luma.core.storage.StoreDir
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Copies picker material into camera-asset storage and enforces transparency for sticker layers. */
class LocalStickerAssetImporter(
    private val fileStore: LumaFileStore,
    private val assetStore: AssetStore,
) {
    suspend fun importSticker(uri: Uri, kind: AssetKind, draftKey: String): GeneratedAsset = withContext(Dispatchers.IO) {
        ensure(kind == AssetKind.BACKGROUND || kind == AssetKind.DECORATION, LumaError.INVALID_STICKER_ASSET)
        val imported = fileStore.importUri(uri, StoreDir.TEMP)
        try {
            val bitmap = BitmapLoader.load(fileStore.resolve(imported.relativePath), maxSide = MAX_SIDE)
            try {
                if (kind == AssetKind.DECORATION) {
                    ensure(TransparentStickerValidator.hasTransparency(bitmap), LumaError.INVALID_STICKER_ASSET)
                }
                val description = if (kind == AssetKind.BACKGROUND) "Gallery background" else "Gallery sticker"
                assetStore.save(
                    bitmap = bitmap,
                    spec = AssetSpec(
                        kind = kind,
                        style = LOCAL_STYLE,
                        description = description,
                        width = bitmap.width,
                        height = bitmap.height,
                    ),
                    adapterKey = GALLERY_ADAPTER,
                    draftKey = draftKey,
                )
            } finally {
                bitmap.recycle()
            }
        } finally {
            fileStore.delete(imported.relativePath)
        }
    }

    private companion object {
        const val MAX_SIDE = 2048
        const val LOCAL_STYLE = "local_sticker"
        const val GALLERY_ADAPTER = "gallery"
    }
}
