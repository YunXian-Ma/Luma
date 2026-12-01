package com.luma.core.data.repository

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import com.luma.core.common.LumaException
import com.luma.core.creation.tools.AssetSpec
import com.luma.core.creation.tools.AssetStore
import com.luma.core.creation.tools.GeneratedAsset
import com.luma.core.model.camera.AssetKind
import com.luma.core.storage.LumaFileStore
import com.luma.core.storage.StoreDir
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class StickerAssetImportTest {
    @Test
    fun opaqueGalleryImageCanBeImportedAsBackgroundAndTempCopyIsRemoved() = runBlocking {
        val context = isolatedContext()
        val fileStore = LumaFileStore(context)
        val assetStore = RecordingAssetStore()
        val uri = registerPng(context, opaquePng(), "background")

        val imported = LocalStickerAssetImporter(fileStore, assetStore)
            .importSticker(uri, AssetKind.BACKGROUND, "draft-1")

        assertEquals(AssetKind.BACKGROUND, imported.kind)
        assertEquals(1, assetStore.saveCount)
        assertEquals("draft-1", assetStore.savedDraftKey)
        assertTrue(File(context.filesDir, StoreDir.TEMP.dir).listFiles().orEmpty().isEmpty())
    }

    @Test
    fun transparentPngCanBeImportedAsDecoration() = runBlocking {
        val context = isolatedContext()
        val fileStore = LumaFileStore(context)
        val assetStore = RecordingAssetStore()
        val uri = registerPng(context, transparentPng(), "overlay")

        val imported = LocalStickerAssetImporter(fileStore, assetStore)
            .importSticker(uri, AssetKind.DECORATION, "draft-2")

        assertEquals(AssetKind.DECORATION, imported.kind)
        assertEquals(1, assetStore.saveCount)
        assertEquals(AssetKind.DECORATION, assetStore.savedSpec?.kind)
    }

    @Test
    fun opaqueGalleryImageIsRejectedAsDecorationBeforeAssetStoreSave() = runBlocking {
        val context = isolatedContext()
        val fileStore = LumaFileStore(context)
        val assetStore = RecordingAssetStore()
        val uri = registerPng(context, opaquePng(), "opaque-overlay")

        val result = runCatching {
            LocalStickerAssetImporter(fileStore, assetStore)
                .importSticker(uri, AssetKind.DECORATION, "draft-3")
        }

        assertEquals("INVALID_STICKER_ASSET", (result.exceptionOrNull() as LumaException).error.name)
        assertEquals(0, assetStore.saveCount)
        assertTrue(File(context.filesDir, StoreDir.TEMP.dir).listFiles().orEmpty().isEmpty())
    }

    private fun registerPng(context: Context, bytes: ByteArray, name: String): Uri {
        val uri = Uri.parse("content://sticker-test/$name.png")
        shadowOf(context.contentResolver).registerInputStream(uri, ByteArrayInputStream(bytes))
        return uri
    }

    private fun opaquePng(): ByteArray = bitmap(alpha = 255)
    private fun transparentPng(): ByteArray = bitmap(alpha = 0)

    private fun bitmap(alpha: Int): ByteArray {
        val image = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.argb(alpha, 200, 80, 20))
        }
        return ByteArrayOutputStream().use { output ->
            image.compress(Bitmap.CompressFormat.PNG, 100, output)
            image.recycle()
            output.toByteArray()
        }
    }

    private fun isolatedContext(): Context {
        val base = RuntimeEnvironment.getApplication()
        val root = File(base.cacheDir, "sticker-assets-${UUID.randomUUID()}").apply { mkdirs() }
        return object : ContextWrapper(base) {
            override fun getFilesDir(): File = File(root, "files").apply { mkdirs() }
        }
    }
}

private class RecordingAssetStore : AssetStore {
    var saveCount = 0
    var savedDraftKey: String? = null
    var savedSpec: AssetSpec? = null

    override suspend fun save(bitmap: Bitmap, spec: AssetSpec, adapterKey: String, draftKey: String): GeneratedAsset {
        saveCount++
        savedDraftKey = draftKey
        savedSpec = spec
        return GeneratedAsset(saveCount.toLong(), spec.kind, spec.width, spec.height, spec.description)
    }

    override suspend fun list(draftKey: String): List<GeneratedAsset> = emptyList()
}
