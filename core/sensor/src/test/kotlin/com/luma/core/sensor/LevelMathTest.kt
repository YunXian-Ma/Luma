package com.luma.core.sensor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LevelMathTest {
    @Test
    fun correctsTiltAroundPortraitAndLandscape() {
        assertEquals(2f, levelCorrection(358)!!, 0f)
        assertEquals(-3f, levelCorrection(93)!!, 0f)
    }

    @Test
    fun hidesLevelWhenOrientationIsUnknown() {
        assertNull(levelCorrection(-1))
    }
}
