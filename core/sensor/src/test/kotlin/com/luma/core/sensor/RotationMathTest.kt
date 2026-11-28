package com.luma.core.sensor

import org.junit.Assert.assertEquals
import org.junit.Test

class RotationMathTest {
    @Test
    fun staysPortraitUntilTiltedPastSixtyDegrees() {
        assertEquals(0, snapRotation(40, 0))
        assertEquals(0, snapRotation(59, 0))
        assertEquals(90, snapRotation(60, 0))
    }

    @Test
    fun doesNotFlickerBackNearTheBoundary() {
        // Once in landscape, a small wobble back toward 45 degrees keeps landscape.
        assertEquals(90, snapRotation(50, 90))
        assertEquals(0, snapRotation(30, 90))
    }

    @Test
    fun wrapsAroundZeroAndIgnoresUnknown() {
        assertEquals(270, snapRotation(285, 0))
        assertEquals(0, snapRotation(355, 270))
        assertEquals(180, snapRotation(-1, 180))
    }

    @Test
    fun animatesAlongTheShortestPath() {
        assertEquals(-90f, shortestRotationTarget(0f, -90), 0.001f)
        // From -270 (same as +90) to 0 should turn back by 90, not spin 270.
        assertEquals(-360f, shortestRotationTarget(-270f, 0), 0.001f)
        assertEquals(90f, shortestRotationTarget(0f, -270), 0.001f)
    }
}
