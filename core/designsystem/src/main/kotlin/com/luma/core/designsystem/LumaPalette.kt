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
    /** Translucent surface for cards that float over [GlassBackdrop]. */
    val glass: Color,
    /** Bright edge that sells the glass; drawn with a fade from top to bottom. */
    val glassEdge: Color,
    val accent: Color,
    val ink: Color,
    val mute: Color,
    /** Shadow colour under cards; keep the alpha low. */
    val spot: Color,
    val nightTop: Color,
    val nightMid: Color,
    val nightBottom: Color,
)

/** The only palette: airy paper tones with a fresh teal accent; surfaces are frosted glass over a soft gradient. */
val StudioPalette = LumaPalette(
    background = Color(0xFFEDF3F1),
    backgroundTint = Color.Transparent,
    card = Color.White,
    glass = Color(0xA8FFFFFF),
    glassEdge = Color(0xFFFFFFFF),
    accent = Color(0xFF2B8070),
    ink = Color(0xFF13211E),
    mute = Color(0xFF5B6D67),
    spot = Color(0x1A13211E),
    nightTop = Color(0xFF2A5B53),
    nightMid = Color(0xFF1B3B37),
    nightBottom = Color(0xFF173F4A),
)

val LocalLumaPalette = staticCompositionLocalOf { StudioPalette }
