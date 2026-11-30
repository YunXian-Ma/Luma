package com.luma.core.creation.remote

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.luma.core.common.LumaError
import com.luma.core.common.fail
import com.luma.core.storage.LumaFileStore
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun interface ReferenceImageDataSource {
    suspend fun dataUrl(relativePath: String): String
}

/** Downsizes picker references before embedding them in a multimodal chat request. */
class LocalReferenceImageDataSource(private val store: LumaFileStore) : ReferenceImageDataSource {
    override suspend fun dataUrl(relativePath: String): String = withContext(Dispatchers.IO) {
        val file = store.resolve(relativePath)
        if (!file.isFile) fail(LumaError.READ_FAILED)
        val source = BitmapFactory.decodeFile(file.absolutePath) ?: fail(LumaError.READ_FAILED)
        val scale = (MAX_SIDE.toFloat() / maxOf(source.width, source.height)).coerceAtMost(1f)
        val bitmap = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                source,
                (source.width * scale).toInt().coerceAtLeast(1),
                (source.height * scale).toInt().coerceAtLeast(1),
                true,
            ).also { source.recycle() }
        } else {
            source
        }
        val encoded = ByteArrayOutputStream().use { out ->
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) fail(LumaError.READ_FAILED)
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }
        bitmap.recycle()
        "data:image/jpeg;base64,$encoded"
    }

    private companion object {
        const val MAX_SIDE = 1024
        const val JPEG_QUALITY = 86
    }
}
