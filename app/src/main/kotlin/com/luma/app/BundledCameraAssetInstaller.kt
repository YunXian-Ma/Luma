package com.luma.app

import android.content.Context
import androidx.annotation.DrawableRes
import com.luma.core.common.LumaError
import com.luma.core.common.ensure
import com.luma.core.image.BitmapLoader
import com.luma.core.storage.LumaFileStore
import com.luma.core.storage.StoreDir
import com.luma.feature.gallery.R as GalleryR
import java.io.File
import java.security.MessageDigest

/** Copies packaged sticker backgrounds into the private paths referenced by the built-in profiles. */
internal class BundledCameraAssetInstaller(
    private val context: Context,
    private val store: LumaFileStore,
) {
    fun install() {
        assets.forEach(::install)
    }

    private fun install(asset: BundledAsset) {
        val target = store.resolve(asset.path)
        if (target.isFile &&
            BitmapLoader.bounds(target) == (asset.width to asset.height) &&
            sha256(target) == asset.sha256
        ) return

        val (temporaryPath, temporaryFile) = store.newFile(StoreDir.TEMP, "jpg", "preset_")
        try {
            context.resources.openRawResource(asset.resourceId).use { input ->
                temporaryFile.outputStream().use { output -> input.copyTo(output) }
            }
            ensure(
                BitmapLoader.bounds(temporaryFile) == (asset.width to asset.height) &&
                    sha256(temporaryFile) == asset.sha256,
                LumaError.DECODE_FAILED,
            )
            target.parentFile?.mkdirs()
            if (target.exists()) ensure(target.delete(), LumaError.ASSET_FAILED)
            ensure(temporaryFile.renameTo(target), LumaError.ASSET_FAILED)
        } finally {
            store.delete(temporaryPath)
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { byte -> (byte.toInt() and 0xFF).toString(16).padStart(2, '0') }
    }

    private data class BundledAsset(
        @DrawableRes val resourceId: Int,
        val path: String,
        val width: Int,
        val height: Int,
        val sha256: String,
    )

    private companion object {
        val assets = listOf(
            BundledAsset(
                GalleryR.drawable.sticker_background_summer_sky,
                "assets/sticker_background_summer_sky.jpg",
                2160,
                4680,
                "e0195343cc33af513cd9759ec8027dfc7888b71e790c17f007bd300d83764844",
            ),
            BundledAsset(
                GalleryR.drawable.sticker_background_sakura_city,
                "assets/sticker_background_sakura_city.jpg",
                2160,
                4320,
                "87117eb5f24c1ed24377ede6011d8a67201e8c5b1511fa45d774dae9e41c6307",
            ),
            BundledAsset(
                GalleryR.drawable.sticker_background_tropical_island,
                "assets/sticker_background_tropical_island.jpg",
                2160,
                3845,
                "47fd5613c7693bf4c3262f858a4412be54240994f0530e927665171a8d742b42",
            ),
        )
    }
}
