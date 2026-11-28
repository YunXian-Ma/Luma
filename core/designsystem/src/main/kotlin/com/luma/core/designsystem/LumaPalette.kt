package com.luma.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Semantic colours of the gallery screens; a theme is one instance of this class. */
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

/** Default low-saturation theme. */
val PaperPalette = LumaPalette(
    background = Color(0xFFF7F6FA),
    backgroundTint = Color(0x1EB7A6F2),
    card = Color(0xFFFFFFFF),
    accent = Color(0xFF7A5CF0),
    ink = Color(0xFF1F1B2E),
    mute = Color(0xFF77718A),
    spot = Color(0x265A4BA0),
    nightTop = Color(0xFF241F3D),
    nightMid = Color(0xFF121122),
    nightBottom = Color(0xFF08080F),
)

val LocalLumaPalette = staticCompositionLocalOf { PaperPalette }
