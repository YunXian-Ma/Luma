package com.luma.core.model.camera

import org.junit.Assert.assertEquals
import org.junit.Test

class PhotoFramingTest {
    @Test
    fun squareFrameFitsEvenWhenWidthExceedsAvailableHeight() {
        assertEquals(FrameSize(240f, 240f), PhotoFraming.SQUARE.fit(480f, 240f))
    }

    @Test
    fun fullHeightFrameFitsWidthWithoutDistortingRatio() {
        assertEquals(FrameSize(360f, 640f), PhotoFraming.NINE_SIXTEEN.fit(360f, 800f))
    }

    @Test
    fun fullFrameDoesNotCropTheAvailablePreview() {
        assertEquals(FrameSize(360f, 770f), PhotoFraming.FULL.fit(360f, 770f))
    }
}
