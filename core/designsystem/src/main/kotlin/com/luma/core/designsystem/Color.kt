package com.luma.core.designsystem

import androidx.compose.ui.graphics.Color

/** Tokens extracted from docs/prototype/v1.0.0.html (see implementation guide section 2.2). */
object LumaColors {
    val BgLight = Color(0xFFEEF0F3)
    val SurfaceLight = Color(0xFFFFFFFF)
    val InkLight = Color(0xFF101114)
    val MuteLight = Color(0xFF6B707A)
    val LineLight = Color(0xFFD9DDE3)
    val AccentBlue = Color(0xFF2F5BFF)

    val CameraBg = Color(0xFF0C0D10)
    val PureBlack = Color(0xFF000000)
    val CamItemBg = Color(0xFF15171B)
    val ErrorCoral = Color(0xFFC2412D)
    val RecordRed = Color(0xFFFF3B30)
    val RecordGlowRed = Color(0xFFFF554B)

    val GlassDark = Color(0x75_0B0D10)
    val GlassTool = Color(0x8C_101216)
    val ModalCard = Color(0xD1_1F2228)
    val OverlayScrim = Color(0x8C_000000)
    val IconBgDark = Color(0x29_FFFFFF)
    val ActiveRingGlass = Color(0x29_E4EBF4)
    val ShutterTop = Color(0xFFFFFFFF)
    val ShutterBottom = Color(0xFFE7E9EC)
    val GridLine = Color(0x57_FFFFFF)
    val ScrimStrong = Color(0x73_000000)
    val ScrimBottom = Color(0x8C_000000)
    val CamBorder = Color(0x47_FFFFFF)

    val IdBlue = Color(0xFF438AD1)
    val IdWhite = Color(0xFFFFFFFF)
    val IdRed = Color(0xFFD94B52)

    // Sticker-pop palette taken from the launcher icon.
    val PopViolet = Color(0xFF5814F7)
    val PopPurple = Color(0xFFAF10F5)
    val PopMagenta = Color(0xFFF51CAF)
    val PopCoral = Color(0xFFFC5C55)
    val PopOrange = Color(0xFFFB820F)
    val PopSunny = Color(0xFFFCB905)
    val PopGradient = listOf(PopViolet, PopPurple, PopMagenta, PopCoral, PopOrange, PopSunny)
    val GalleryPaper = Color(0xFFF6F3FF)
    val NightTop = Color(0xFF3B1A8F)
    val NightMid = Color(0xFF14102A)
    val NightBottom = Color(0xFF08070F)
}
