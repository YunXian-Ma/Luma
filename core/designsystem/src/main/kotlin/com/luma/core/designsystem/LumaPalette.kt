package com.luma.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** 图库及工作室页面的语义化调色板。 */
@Immutable
data class LumaPalette(
    val background: Color,
    /** 背景角落的柔和光晕，保持低透明度。 */
    val backgroundTint: Color,
    val card: Color,
    /** 悬浮在 [GlassBackdrop] 之上的半透明玻璃卡片表面。 */
    val glass: Color,
    /** 营造玻璃质感的亮色边缘，从上到下渐变淡出。 */
    val glassEdge: Color,
    val accent: Color,
    val ink: Color,
    val mute: Color,
    /** 卡片下方的环境阴影颜色，保持低透明度。 */
    val spot: Color,
    val nightTop: Color,
    val nightMid: Color,
    val nightBottom: Color,
)

/** 唯一的全局调色板：通透的纸张底色搭配清新的青绿点缀，表面为柔和渐变之上的磨砂玻璃效果。 */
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

/** 提供当前 [LumaPalette] 的 CompositionLocal。 */
val LocalLumaPalette = staticCompositionLocalOf { StudioPalette }
