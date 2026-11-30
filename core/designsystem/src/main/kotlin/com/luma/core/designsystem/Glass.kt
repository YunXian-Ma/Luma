package com.luma.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Height the floating library bar covers at the bottom; scrolling screens add it as bottom padding. */
val LocalBottomBarInset = compositionLocalOf { 0.dp }

/**
 * Frosted-glass surface: a translucent fill, a bright edge that fades towards the bottom and a soft
 * shadow. It stays readable on [GlassBackdrop] without blurring what is behind it.
 */
@Composable
fun Modifier.glass(shape: Shape, elevation: Dp = 6.dp, fill: Color = LocalLumaPalette.current.glass): Modifier {
    val palette = LocalLumaPalette.current
    return this
        .shadow(elevation, shape, clip = false, ambientColor = palette.spot, spotColor = palette.spot)
        .clip(shape)
        .background(fill)
        .border(1.dp, Brush.verticalGradient(listOf(palette.glassEdge, palette.glassEdge.copy(alpha = 0.25f))), shape)
}

/** Soft mint, sky and peach light pools on a pale gradient, so glass has something to pick up. */
@Composable
fun GlassBackdrop(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val palette = LocalLumaPalette.current
    Box(
        modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFFF1F7F5), palette.background, Color(0xFFE8EFF6))))
            .drawBehind {
                fun pool(color: Color, cx: Float, cy: Float, radius: Float) = drawCircle(
                    Brush.radialGradient(listOf(color, Color.Transparent), center = Offset(size.width * cx, size.height * cy), radius = radius),
                    radius, Offset(size.width * cx, size.height * cy),
                )
                pool(Color(0x8CA5E3D2), 0.1f, 0.06f, size.width * 0.85f)
                pool(Color(0x80AFCDF5), 0.95f, 0.38f, size.width * 0.8f)
                pool(Color(0x66F7D6C4), 0.05f, 0.82f, size.width * 0.75f)
            },
        content = content,
    )
}
