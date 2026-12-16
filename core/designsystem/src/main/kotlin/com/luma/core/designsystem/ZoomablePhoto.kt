package com.luma.core.designsystem

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.crossfade
import java.io.File
import kotlinx.coroutines.launch

private const val MAX_ZOOM = 5f
private const val DOUBLE_TAP_ZOOM = 2.5f

/**
 * 支持双指捏合缩放（1x..5x）、平移拖拽以及围绕点击点双击放大的容器。
 * 仅在多指捏合或已处于放大状态时消费手势事件，因此在 1x 缩放时父级 Pager 仍可正常左右滑动、父级拖拽手势也不受影响。
 * 每当 [key] 变化时自动重置缩放与偏移。
 */
@Composable
fun ZoomableBox(
    key: Any?,
    modifier: Modifier = Modifier,
    onTap: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    var scale by remember(key) { mutableFloatStateOf(1f) }
    var offset by remember(key) { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }

    // 将平移偏移量限制在当前缩放倍数下的可视边界内
    fun clamp(raw: Offset, atScale: Float): Offset {
        val maxX = size.width * (atScale - 1f) / 2f
        val maxY = size.height * (atScale - 1f) / 2f
        return Offset(raw.x.coerceIn(-maxX, maxX), raw.y.coerceIn(-maxY, maxY))
    }

    // 使用弹簧动画平滑过渡到目标缩放与偏移
    fun animateTo(targetScale: Float, targetOffset: Offset) {
        val startScale = scale
        val startOffset = offset
        scope.launch {
            animate(0f, 1f, animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) { t, _ ->
                scale = lerp(startScale, targetScale, t)
                offset = lerp(startOffset, targetOffset, t)
            }
        }
    }

    Box(
        modifier
            .onSizeChanged { size = it }
            .pointerInput(key) {
                detectTapGestures(
                    onDoubleTap = { tap ->
                        if (scale > 1.05f) {
                            animateTo(1f, Offset.Zero)
                        } else {
                            // 以双击位置为中心放大，使点击点在放大后尽量保持在屏幕原位
                            val fromCenter = tap - Offset(size.width / 2f, size.height / 2f)
                            animateTo(DOUBLE_TAP_ZOOM, clamp(fromCenter - fromCenter * DOUBLE_TAP_ZOOM, DOUBLE_TAP_ZOOM))
                        }
                    },
                    onTap = { onTap?.invoke() },
                )
            }
            .pointerInput(key) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val fingers = event.changes.count { it.pressed }
                        if (fingers > 1 || scale > 1f) {
                            val centroid = event.calculateCentroid(useCurrent = true)
                            if (centroid.isSpecified) {
                                val focus = centroid - Offset(size.width / 2f, size.height / 2f)
                                val next = (scale * event.calculateZoom()).coerceIn(1f, MAX_ZOOM)
                                // 缩放时保持双指中心点下的内容位置不动，再叠加平移增量
                                val moved = focus - (focus - offset) * (next / scale) + event.calculatePan()
                                scale = next
                                offset = clamp(moved, next)
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                    // 接近原始大小时自动吸附回 1x
                    if (scale < 1.02f) {
                        scale = 1f
                        offset = Offset.Zero
                    }
                }
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            },
        content = content,
    )
}

/**
 * 按图片自身宽高比自适应排版的照片展示组件，避免出现黑边或多余外框。
 * 不透明照片带有圆角和柔和投影；[frameless] 为 true 的透明抠图则无框无影、直接悬浮。
 * 支持双指缩放、双击放大与单击回调 [onTap]。
 */
@Composable
fun FramedPhoto(
    file: File,
    modifier: Modifier = Modifier,
    frameless: Boolean = false,
    onTap: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val painter = rememberAsyncImagePainter(ImageRequest.Builder(context).data(file).crossfade(true).build())
    val state by painter.state.collectAsState()
    // 从已加载的 Painter 中读取图片真实宽高比
    val ratio = (state as? AsyncImagePainter.State.Success)?.painter?.intrinsicSize
        ?.takeIf { it.isSpecified && it.width > 0f && it.height > 0f }
        ?.let { it.width / it.height }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val containerRatio = if (maxHeight.value > 0f) maxWidth.value / maxHeight.value else 1f
        val shape = RoundedCornerShape(18.dp)
        val frame = if (ratio == null) {
            Modifier.fillMaxSize()
        } else {
            // 根据图片与容器宽高比关系决定优先适配高度还是宽度
            Modifier.aspectRatio(ratio, matchHeightConstraintsFirst = ratio < containerRatio)
        }
        Box(
            frame.then(
                if (frameless || ratio == null) Modifier
                else Modifier.shadow(22.dp, shape, ambientColor = Color.Black.copy(alpha = 0.5f), spotColor = Color.Black.copy(alpha = 0.5f)).clip(shape),
            ),
        ) {
            ZoomableBox(key = file, modifier = Modifier.fillMaxSize(), onTap = onTap) {
                Image(painter, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            }
        }
    }
}
