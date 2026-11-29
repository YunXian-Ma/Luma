package com.luma.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Semantic colours of the library screens. */
@Immutable
data class LumaPalette(
    val background: Color,
    /** Soft glow in the top corner of the background; keep the alpha low. */
    val backgroundTint: Color,
    val card: Color,
    val accent: Color,
    val ink: Color,
    val mute: Color,
    /** Shadow colour under cards; keep the alpha low. */
    val spot: Color,
    val nightTop: Color,
    val nightMid: Color,
    val nightBottom: Color,
)

/** The only palette: quiet paper greys with a muted slate accent. */
val StudioPalette = LumaPalette(
    background = Color(0xFFF3F5F4),
    backgroundTint = Color.Transparent,
    card = Color.White,
    accent = Color(0xFF35635C),
    ink = Color(0xFF182824),
    mute = Color(0xFF566862),
    spot = Color(0x17182824),
    nightTop = Color(0xFF232F2C),
    nightMid = Color(0xFF151D1B),
    nightBottom = Color(0xFF0D1110),
)

val LocalLumaPalette = staticCompositionLocalOf { StudioPalette }
