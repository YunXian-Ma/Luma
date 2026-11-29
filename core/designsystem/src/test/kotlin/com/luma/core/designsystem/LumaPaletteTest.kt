package com.luma.core.designsystem

import org.junit.Assert.assertTrue
import org.junit.Test

class LumaPaletteTest {
    @Test
    fun glowAndShadowStayLow() {
        assertTrue("tint alpha ${StudioPalette.backgroundTint.alpha}", StudioPalette.backgroundTint.alpha <= 0.12f + 0.001f)
        assertTrue("spot alpha ${StudioPalette.spot.alpha}", StudioPalette.spot.alpha <= 0.15f + 0.001f)
    }
}
