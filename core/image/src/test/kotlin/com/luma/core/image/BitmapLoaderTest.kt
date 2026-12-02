package com.luma.core.image

import android.graphics.Bitmap
import androidx.exifinterface.media.ExifInterface
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class BitmapLoaderTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun exifRotationAppliedBeforeMatte() {
        val image = File(temporaryFolder.root, "portrait.jpg")
        val bitmap = Bitmap.createBitmap(4, 2, Bitmap.Config.ARGB_8888)
        image.outputStream().use { output ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 100, output)
        }
        ExifInterface(image.absolutePath).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }

        val loaded = BitmapLoader.load(image)

        assertEquals(2, loaded.width)
        assertEquals(4, loaded.height)
    }
}
