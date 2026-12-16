package com.luma.feature.camera

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode as ComposeBlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luma.core.common.formatDuration
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LocalMedia
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.workflow.AssetFit
import com.luma.core.workflow.BlendMode as WorkflowBlendMode
import com.luma.core.workflow.PreviewOverlay
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 录制中状态指示胶囊：闪烁的红点搭配等宽已录制时长，随设备方向保持正向。 */
@Composable
internal fun RecordingBadge(elapsedMs: Long, rotation: Float, modifier: Modifier = Modifier) {
    val blink by rememberInfiniteTransition(label = "recDot")
        .animateFloat(1f, 0.35f, infiniteRepeatable(tween(1000), RepeatMode.Reverse), label = "recDotAlpha")
    Row(
        modifier
            .graphicsLayer { rotationZ = rotation }
            .clip(LumaShapes.Pill)
            .background(Color.Black.copy(alpha = 0.5f))
            .padding(horizontal = 11.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(Modifier.size(8.dp).alpha(blink).background(LumaColors.RecordRed, LumaShapes.Circle))
        Text(formatDuration(elapsedMs), style = LumaType.Caption.copy(fontSize = 13.sp, fontFeatureSettings = "tnum"), color = Color.White)
    }
}

/**
 * 双指捏合变焦指示条：
 * 采用对数刻度映射 [minZoom] 到 [maxZoom]（使 1x-2x 与 2x-4x 拥有相同的滑动空间），
 * 若支持超广角则标注 1x 刻度线，并在滑块上方以始终正向的胶囊展示当前倍率。
 */
@Composable
internal fun ZoomBar(zoom: Float, minZoom: Float, maxZoom: Float, rotation: Float, modifier: Modifier = Modifier) {
    val span = (ln(maxZoom) - ln(minZoom)).coerceAtLeast(0.0001f)
    // 将倍率转换为对数比例 [0f, 1f]
    fun fraction(z: Float) = ((ln(z.coerceIn(minZoom, maxZoom)) - ln(minZoom)) / span).coerceIn(0f, 1f)
    val trackWidth = 220.dp

    BoxWithConstraints(modifier.width(trackWidth).height(56.dp)) {
        val thumbX = maxWidth * fraction(zoom)
        Text(
            String.format(Locale.US, "%.1f×", zoom),
            style = LumaType.Tiny.copy(fontFeatureSettings = "tnum"),
            color = Color.White,
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(x = thumbX - 22.dp)
                .width(44.dp)
                .graphicsLayer { rotationZ = rotation }
                .clip(LumaShapes.Pill)
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(vertical = 4.dp),
            textAlign = TextAlign.Center,
        )
        Canvas(Modifier.align(Alignment.BottomStart).width(trackWidth).height(20.dp)) {
            val y = size.height / 2
            val stroke = 2.dp.toPx()
            drawLine(Color.White.copy(alpha = 0.3f), Offset(0f, y), Offset(size.width, y), stroke, StrokeCap.Round)
            val x = size.width * fraction(zoom)
            drawLine(Color.White, Offset(0f, y), Offset(x, y), stroke, StrokeCap.Round)
            // 当镜头支持广角（minZoom < 1）时，绘制 1.0x 基准刻度线
            if (minZoom < 1f) {
                val oneX = size.width * fraction(1f)
                drawLine(Color.White.copy(alpha = 0.8f), Offset(oneX, y - 5.dp.toPx()), Offset(oneX, y + 5.dp.toPx()), 1.5.dp.toPx())
            }
            drawCircle(Color.White, 7.dp.toPx(), Offset(x, y))
        }
    }
}

/** 九宫格三分法辅助线叠层；全屏模式下 [inset] 会避开顶部栏和底部转盘区域。 */
@Composable
internal fun GridOverlay(modifier: Modifier, inset: Boolean) {
    Canvas(modifier) {
        val top = if (inset) size.height * 0.14f else 0f
        val bottom = if (inset) size.height * 0.84f else size.height
        val h = bottom - top
        val stroke = 1.dp.toPx()
        for (i in 1..2) {
            val x = size.width * i / 3f
            drawLine(LumaColors.GridLine, Offset(x, top), Offset(x, bottom), stroke)
            val y = top + h * i / 3f
            drawLine(LumaColors.GridLine, Offset(0f, y), Offset(size.width, y), stroke)
        }
    }
}

/**
 * 工作流相机的画布级素材装饰叠层，来源为 [com.luma.core.workflow.PreviewPlan]，
 * 绘制在与 [GridOverlay] 相同的取景框区域内。纯视觉展示且不绑定任何触摸输入，
 * 确保不会拦截取景器的双指缩放手势；若素材文件已被删除而无法解析，则静默跳过。
 */
@Composable
internal fun WorkflowOverlays(overlays: List<PreviewOverlay>, file: suspend (Long) -> File?, modifier: Modifier) {
    if (overlays.isEmpty()) return
    BoxWithConstraints(modifier) {
        for (overlay in overlays) {
            WorkflowOverlayItem(
                overlay = overlay,
                file = file,
                frameWidth = maxWidth,
                frameHeight = maxHeight,
                modifier = Modifier.align(Alignment.TopStart),
            )
        }
    }
}

/** 单个工作流叠加素材渲染项，按锚点、缩放、旋转、透明度和混合模式定位绘制。 */
@Composable
private fun WorkflowOverlayItem(
    overlay: PreviewOverlay,
    file: suspend (Long) -> File?,
    frameWidth: Dp,
    frameHeight: Dp,
    modifier: Modifier,
) {
    // 在 IO 线程异步解析素材文件路径
    val assetFile by produceState<File?>(null, overlay.assetId) {
        value = withContext(Dispatchers.IO) { file(overlay.assetId) }
    }
    val width = frameWidth * overlay.scale
    val height = frameHeight * overlay.scale
    assetFile?.let {
        LocalMedia(
            file = it,
            contentScale = overlay.fit.toContentScale(),
            modifier = modifier
                .offset(x = frameWidth * overlay.anchorX - width / 2, y = frameHeight * overlay.anchorY - height / 2)
                .width(width)
                .height(height)
                .graphicsLayer {
                    rotationZ = overlay.rotationDeg
                    alpha = overlay.opacity
                    blendMode = overlay.mode.toComposeBlendMode()
                    // 启用离屏合成以确保 BlendMode 正确作用于下层预览
                    compositingStrategy = CompositingStrategy.Offscreen
                },
        )
    }
}

private fun AssetFit.toContentScale(): ContentScale = when (this) {
    AssetFit.COVER -> ContentScale.Crop
    AssetFit.CONTAIN -> ContentScale.Fit
    AssetFit.STRETCH -> ContentScale.FillBounds
}

private fun WorkflowBlendMode.toComposeBlendMode(): ComposeBlendMode = when (this) {
    WorkflowBlendMode.NORMAL -> ComposeBlendMode.SrcOver
    WorkflowBlendMode.SCREEN -> ComposeBlendMode.Screen
    WorkflowBlendMode.ADD -> ComposeBlendMode.Plus
    WorkflowBlendMode.MULTIPLY -> ComposeBlendMode.Multiply
}

/** 水平仪叠层：外侧固定基准刻度线 + 随设备倾斜旋转的活动准星，接近水平（±1°）时高亮主题色。 */
@Composable
internal fun LevelOverlay(correction: Float, upright: Float, modifier: Modifier) {
    val tint = if (abs(correction) <= 1f) LocalLumaPalette.current.accent else Color.White
    Canvas(modifier.graphicsLayer { rotationZ = upright }.size(104.dp, 24.dp)) {
        val y = size.height / 2f
        val marker = size.width * 0.13f
        drawLine(Color.White, Offset(0f, y), Offset(marker, y), 2.dp.toPx(), StrokeCap.Round)
        drawLine(Color.White, Offset(size.width - marker, y), Offset(size.width, y), 2.dp.toPx(), StrokeCap.Round)
    }
    Canvas(modifier.graphicsLayer { rotationZ = upright + correction }.size(64.dp, 24.dp)) {
        val y = size.height / 2f
        val start = Offset(0f, y)
        val end = Offset(size.width, y)
        drawLine(Color.Black.copy(alpha = 0.55f), start, end, 5.dp.toPx(), StrokeCap.Round)
        drawLine(tint, start, end, 2.dp.toPx(), StrokeCap.Round)
    }
}

/** 柔和文字阴影，确保白色标签在明亮取景画面上依然清晰可读。 */
