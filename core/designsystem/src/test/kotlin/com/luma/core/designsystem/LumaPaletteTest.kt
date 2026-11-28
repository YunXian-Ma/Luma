package com.luma.core.designsystem

import org.junit.Assert.assertTrue
import org.junit.Test

class LumaPaletteTest {
    @Test
    fun paperGlowAndShadowStayLow() {
        assertTrue("tint alpha ${PaperPalette.backgroundTint.alpha}", PaperPalette.backgroundTint.alpha <= 0.12f + 0.001f)
        assertTrue("spot alpha ${PaperPalette.spot.alpha}", PaperPalette.spot.alpha <= 0.15f + 0.001f)
    }
}
