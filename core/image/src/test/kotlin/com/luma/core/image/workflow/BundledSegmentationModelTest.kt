package com.luma.core.image.workflow

import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BundledSegmentationModelTest {
    @Test
    fun selectedSegmentationModelIsBundledAndMatchesChecksum() {
        val model = RuntimeEnvironment.getApplication().assets
            .open("selfie_multiclass_256x256.tflite")
            .use { it.readBytes() }

        assertEquals(16_371_837, model.size)
        assertEquals("c6748b1253a99067ef71f7e26ca71096cd449baefa8f101900ea23016507e0e0", sha256(model))
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { byte ->
            (byte.toInt() and 0xFF).toString(16).padStart(2, '0')
        }
}
