package com.luma.core.designsystem

import androidx.compose.ui.graphics.Color

/** 从 docs/prototype/v1.0.0.html 提取的设计系统颜色令牌（参见实现指南第 2.2 节）。 */
object LumaColors {
    // 浅色图库/工作台界面色彩
    val BgLight = Color(0xFFEEF0F3)
    val SurfaceLight = Color(0xFFFFFFFF)
    val InkLight = Color(0xFF101114)
    val MuteLight = Color(0xFF6B707A)
    val LineLight = Color(0xFFD9DDE3)
    val AccentBlue = Color(0xFF2F5BFF)

    // 深色相机与取景器界面色彩
    val CameraBg = Color(0xFF0C0D10)
    val PureBlack = Color(0xFF000000)
    val CamItemBg = Color(0xFF15171B)
    val ErrorCoral = Color(0xFFC2412D)
    val RecordRed = Color(0xFFFF3B30)
    val RecordGlowRed = Color(0xFFFF554B)

    // 半透明毛玻璃、遮罩与控件叠层色彩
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

    // 证件照预设背景色（蓝、白、红）
    val IdBlue = Color(0xFF438AD1)
    val IdWhite = Color(0xFFFFFFFF)
    val IdRed = Color(0xFFD94B52)

    /** 仅在深色表面少量使用的暖黄铜色高亮（如撤销链接、页码指示器）。 */
    val Brass = Color(0xFFC9A86A)
}
