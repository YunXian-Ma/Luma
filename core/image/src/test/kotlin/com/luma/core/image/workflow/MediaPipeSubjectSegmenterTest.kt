package com.luma.core.image.workflow

import android.graphics.Bitmap
import android.graphics.Color
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class MediaPipeSubjectSegmenterTest {
    @Test
    fun selfieMulticlassUsesNonBackgroundConfidence() {
        val backgroundConfidence = floatArrayOf(1f, 0.25f, 0.8f, 0f)

        val personConfidence = selfieMulticlassPersonConfidence(backgroundConfidence)

        assertArrayEquals(floatArrayOf(0f, 0.75f, 0.2f, 1f), personConfidence, 0.000001f)
    }

    @Test
    fun concurrentMatteCallsKeepEachInputMaskAssociated() {
        val activeCalls = AtomicInteger()
        val maximumActiveCalls = AtomicInteger()
        val bothCallsEnteredInference = CountDownLatch(2)
        val inference = PersonConfidenceInference { photo ->
            val active = activeCalls.incrementAndGet()
            maximumActiveCalls.updateAndGet { current -> maxOf(current, active) }
            bothCallsEnteredInference.countDown()
            try {
                bothCallsEnteredInference.await(250, TimeUnit.MILLISECONDS)
                val color = photo.getPixel(0, 0)
                if (Color.red(color) > Color.blue(color)) {
                    FloatArray(photo.width * photo.height) { 1f }
                } else {
                    FloatArray(photo.width * photo.height) { if (it == 0) 1f else 0f }
                }
            } finally {
                activeCalls.decrementAndGet()
            }
        }
        val segmenter = MediaPipeSubjectSegmenter(inference)
        val photos = listOf(solidPhoto(Color.RED), solidPhoto(Color.BLUE))
        val executor = Executors.newFixedThreadPool(2)
        val start = CountDownLatch(1)
        val mattes = mutableListOf<Bitmap>()

        try {
            val futures = photos.map { photo ->
                executor.submit<Bitmap> {
                    start.await()
                    segmenter.matte(photo)
                }
            }
            start.countDown()
            mattes += futures.map { it.get(3, TimeUnit.SECONDS) }

            assertEquals(1, maximumActiveCalls.get())
            assertEquals(255, Color.alpha(mattes[0].getPixel(9, 9)))
            assertEquals(0, Color.alpha(mattes[1].getPixel(9, 9)))
            assertEquals(255, Color.alpha(mattes[1].getPixel(0, 0)))
        } finally {
            executor.shutdownNow()
            photos.forEach(Bitmap::recycle)
            mattes.forEach(Bitmap::recycle)
        }
    }

    private fun solidPhoto(color: Int): Bitmap =
        Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
}
