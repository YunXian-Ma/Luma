package com.luma.feature.gallery.edit

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.luma.core.designsystem.LumaColors
import com.luma.core.model.edit.EditBlurMode
import com.luma.core.model.edit.PhotoEditParams
import kotlin.math.abs
import kotlin.math.min

/** 裁剪框可拖拽热区枚举（四角控制点与整体移动区域）。 */
private enum class CropHandle { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, MOVE }

/**
 * 编辑器中央预览舞台：按容器宽高自适应居中绘制预览图，并在对应页签下叠加可交互的裁剪框或虚化焦点控制层。
 */
@Composable
internal fun EditorPreviewStage(
    bitmap: Bitmap,
    params: PhotoEditParams,
    activeTab: EditorTab,
    comparingOriginal: Boolean,
    onCropChange: (Float, Float, Float, Float) -> Unit,
    onBlurCenterChange: (Float, Float) -> Unit,
) {
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val boxW = with(density) { maxWidth.toPx() }
        val boxH = with(density) { maxHeight.toPx() }
        val imgAspect = bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1)
        val boxAspect = boxW / boxH.coerceAtLeast(1f)
        val drawW = if (imgAspect > boxAspect) boxW else boxH * imgAspect
        val drawH = if (imgAspect > boxAspect) boxW / imgAspect else boxH
        val drawWDp = with(density) { drawW.toDp() }
        val drawHDp = with(density) { drawH.toDp() }

        Box(Modifier.size(drawWDp, drawHDp)) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize(),
            )

            if (!comparingOriginal && activeTab == EditorTab.CROP) {
                CropOverlay(
                    left = params.cropLeft,
                    top = params.cropTop,
                    right = params.cropRight,
                    bottom = params.cropBottom,
                    onChange = onCropChange,
                )
            } else if (!comparingOriginal && activeTab == EditorTab.BLUR &&
                (params.blurMode == EditBlurMode.LOCAL || params.blurMode == EditBlurMode.RADIAL)
            ) {
                BlurFocusOverlay(
                    cx = params.blurCenterX,
                    cy = params.blurCenterY,
                    radius = params.blurRadius,
                    showRadiusRing = params.blurMode == EditBlurMode.LOCAL,
                    onChange = onBlurCenterChange,
                )
            }
        }
    }
}

/** 裁剪交互叠加层：绘制半透明遮罩、三分法辅助线与四角手柄，支持拖拽四角缩放及框内平移。 */
@Composable
private fun CropOverlay(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    onChange: (Float, Float, Float, Float) -> Unit,
) {
    var activeHandle by remember { mutableStateOf<CropHandle?>(null) }
    Canvas(
        Modifier
            .fillMaxSize()
            .pointerInput(left, top, right, bottom) {
                detectDragGestures(
                    onDragStart = { pos ->
                        val nx = pos.x / size.width
                        val ny = pos.y / size.height
                        val tol = 0.09f
                        activeHandle = when {
                            abs(nx - left) < tol && abs(ny - top) < tol -> CropHandle.TOP_LEFT
                            abs(nx - right) < tol && abs(ny - top) < tol -> CropHandle.TOP_RIGHT
                            abs(nx - left) < tol && abs(ny - bottom) < tol -> CropHandle.BOTTOM_LEFT
                            abs(nx - right) < tol && abs(ny - bottom) < tol -> CropHandle.BOTTOM_RIGHT
                            nx in left..right && ny in top..bottom -> CropHandle.MOVE
                            else -> null
                        }
                    },
                    onDragEnd = { activeHandle = null },
                    onDragCancel = { activeHandle = null },
                ) { change, drag ->
                    change.consume()
                    val dx = drag.x / size.width
                    val dy = drag.y / size.height
                    val minSpan = 0.15f
                    var l = left
                    var t = top
                    var r = right
                    var b = bottom
                    when (activeHandle) {
                        CropHandle.TOP_LEFT -> {
                            l = (l + dx).coerceIn(0f, r - minSpan)
                            t = (t + dy).coerceIn(0f, b - minSpan)
                        }
                        CropHandle.TOP_RIGHT -> {
                            r = (r + dx).coerceIn(l + minSpan, 1f)
                            t = (t + dy).coerceIn(0f, b - minSpan)
                        }
                        CropHandle.BOTTOM_LEFT -> {
                            l = (l + dx).coerceIn(0f, r - minSpan)
                            b = (b + dy).coerceIn(t + minSpan, 1f)
                        }
                        CropHandle.BOTTOM_RIGHT -> {
                            r = (r + dx).coerceIn(l + minSpan, 1f)
                            b = (b + dy).coerceIn(t + minSpan, 1f)
                        }
                        CropHandle.MOVE -> {
                            val w = r - l
                            val h = b - t
                            l = (l + dx).coerceIn(0f, 1f - w)
                            t = (t + dy).coerceIn(0f, 1f - h)
                            r = l + w
                            b = t + h
                        }
                        null -> Unit
                    }
                    onChange(l, t, r, b)
                }
            },
    ) {
        val w = size.width
        val h = size.height
        val cl = left * w
        val ct = top * h
        val cr = right * w
        val cb = bottom * h
        val mask = Color.Black.copy(alpha = 0.55f)
        drawRect(mask, Offset.Zero, Size(w, ct))
        drawRect(mask, Offset(0f, cb), Size(w, h - cb))
        drawRect(mask, Offset(0f, ct), Size(cl, cb - ct))
        drawRect(mask, Offset(cr, ct), Size(w - cr, cb - ct))

        drawRect(Color.White, Offset(cl, ct), Size(cr - cl, cb - ct), style = Stroke(width = 2.dp.toPx()))
        val thirdW = (cr - cl) / 3f
        val thirdH = (cb - ct) / 3f
        for (i in 1..2) {
            drawLine(Color.White.copy(alpha = 0.4f), Offset(cl + thirdW * i, ct), Offset(cl + thirdW * i, cb), strokeWidth = 1.dp.toPx())
            drawLine(Color.White.copy(alpha = 0.4f), Offset(cl, ct + thirdH * i), Offset(cr, ct + thirdH * i), strokeWidth = 1.dp.toPx())
        }
        val rHandle = 6.dp.toPx()
        listOf(Offset(cl, ct), Offset(cr, ct), Offset(cl, cb), Offset(cr, cb)).forEach { pt ->
            drawCircle(LumaColors.Brass, radius = rHandle, center = pt)
        }
    }
}

/** 虚化焦点叠加层：支持点击或拖拽设置局部/径向虚化的中心点，并在局部虚化模式下显示清晰半径圆环。 */
@Composable
private fun BlurFocusOverlay(
    cx: Float,
    cy: Float,
    radius: Float,
    showRadiusRing: Boolean,
    onChange: (Float, Float) -> Unit,
) {
    Canvas(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    onChange(
                        (pos.x / size.width).coerceIn(0.05f, 0.95f),
                        (pos.y / size.height).coerceIn(0.05f, 0.95f),
                    )
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    onChange(
                        (change.position.x / size.width).coerceIn(0.05f, 0.95f),
                        (change.position.y / size.height).coerceIn(0.05f, 0.95f),
                    )
                }
            },
    ) {
        val center = Offset(cx * size.width, cy * size.height)
        if (showRadiusRing) {
            val rPx = radius * min(size.width, size.height)
            drawCircle(Color.White.copy(alpha = 0.7f), radius = rPx, center = center, style = Stroke(width = 1.5.dp.toPx()))
        }
        drawCircle(LumaColors.Brass, radius = 6.dp.toPx(), center = center)
        drawCircle(Color.White, radius = 12.dp.toPx(), center = center, style = Stroke(width = 1.5.dp.toPx()))
    }
}
