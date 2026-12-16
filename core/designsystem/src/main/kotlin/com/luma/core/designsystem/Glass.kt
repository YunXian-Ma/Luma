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

/** 底部悬浮图库导航栏占用的高度；可滚动页面需以此值作为底部内边距，避免内容被遮挡。 */
val LocalBottomBarInset = compositionLocalOf { 0.dp }

/**
 * 磨砂玻璃表面修饰符：包含半透明填充、顶部高光向下渐隐的边框以及柔和阴影。
 * 在无需实时背景模糊的前提下，能够在 [GlassBackdrop] 上保持良好的可读性。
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

/**
 * 浅色渐变背景配合柔和的薄荷绿、天蓝与蜜桃色光斑，为上层磨砂玻璃控件提供丰富的色彩透出感。
 */
@Composable
fun GlassBackdrop(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val palette = LocalLumaPalette.current
    Box(
        modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFFF1F7F5), palette.background, Color(0xFFE8EFF6))))
            .drawBehind {
                // 在指定相对位置绘制径向渐变光斑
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
