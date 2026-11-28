package com.luma.core.image

import org.junit.Assert.assertEquals
import org.junit.Test

class SquareCropTest {
    @Test
    fun portraitCropsTheVerticalCentre() {
        assertEquals(CropRect(left = 0, top = 891, size = 1458), SquareCrop.center(1458, 3240))
    }

    @Test
    fun landscapeCropsTheHorizontalCentre() {
        assertEquals(CropRect(left = 100, top = 0, size = 300), SquareCrop.center(500, 300))
    }

    @Test
    fun squareStaysWhole() {
        assertEquals(CropRect(0, 0, 640), SquareCrop.center(640, 640))
    }
}
