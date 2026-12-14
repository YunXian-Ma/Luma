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
    fun largePhotoUsesBoundedInferenceAndKeepsOriginalPixelDetail() {
        val segmenter = MediaPipeSubjectSegmenter(SelfieInference { input ->
            assertEquals(1024, input.width)
            assertEquals(16, input.height)
            SelfieConfidences(FloatArray(input.width * input.height), FloatArray(input.width * input.height))
        })
        val photo = Bitmap.createBitmap(2048, 32, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.RED)
            setPixel(1001, 15, Color.BLUE)
        }
        val matte = segmenter.matte(photo)
        assertEquals(photo.width, matte.width)
        assertEquals(photo.height, matte.height)
        assertEquals(Color.BLUE, matte.getPixel(1001, 15))
        assertEquals(Color.RED, matte.getPixel(1002, 15))
        matte.recycle()
        photo.recycle()
    }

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
        val inference = SelfieInference { photo ->
            val active = activeCalls.incrementAndGet()
            maximumActiveCalls.updateAndGet { current -> maxOf(current, active) }
            bothCallsEnteredInference.countDown()
            try {
                bothCallsEnteredInference.await(250, TimeUnit.MILLISECONDS)
                val color = photo.getPixel(0, 0)
                val person = if (Color.red(color) > Color.blue(color)) {
                    FloatArray(photo.width * photo.height) { 1f }
                } else {
                    FloatArray(photo.width * photo.height) { if (it == 0) 1f else 0f }
                }
                SelfieConfidences(FloatArray(person.size) { 1f - person[it] }, FloatArray(person.size))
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

    @Test
    fun faceCropIsASquareAroundTheFaceLiftedTowardsTheHair() {
        val width = 100
        val height = 200
        val face = FloatArray(width * height)
        for (y in 80 until 120) for (x in 40 until 60) face[y * width + x] = 0.9f

        val bounds = faceCropBounds(face, width, height)!!

        assertEquals(76, bounds.width())
        assertEquals(bounds.width(), bounds.height())
        assertEquals(12, bounds.left)
        assertEquals(57, bounds.top)
    }

    @Test
    fun faceCropIsNullWithoutEnoughFace() {
        assertEquals(null, faceCropBounds(FloatArray(100 * 100), 100, 100))
    }

    private fun solidPhoto(color: Int): Bitmap =
        Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
}
