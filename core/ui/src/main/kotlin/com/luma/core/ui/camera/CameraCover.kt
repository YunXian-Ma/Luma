package com.luma.core.ui.camera

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.compose.AsyncImage
import com.luma.core.model.camera.BuiltInCameraKey
import com.luma.core.model.camera.CameraKind
import com.luma.core.model.camera.CameraProfile
import com.luma.core.ui.R
import com.luma.core.workflow.CameraWorkflowMode
import com.luma.core.workflow.parseWorkflow

/** 相机图标背后的双色渐变色值；[deep] 同时用于深色底衬渐变。 */
internal data class CoverColors(val light: Color, val deep: Color)

/** 各相机类型对应的默认渐变配色预设。 */
internal object Cover {
    val Native = CoverColors(Color(0xFF63D6C0), Color(0xFF1F8F86))
    val Portrait = CoverColors(Color(0xFFB69CFF), Color(0xFF6A4FE0))
    val Grid = CoverColors(Color(0xFFFFC46B), Color(0xFFF2762E))
    val Gif = CoverColors(Color(0xFFFF9EC4), Color(0xFFE5416F))
    val Custom = CoverColors(Color(0xFF7DB7FF), Color(0xFF2F6BE0))
    val Ai = CoverColors(Color(0xFFC1A7FF), Color(0xFF6950D8))
    val Sticker = CoverColors(Color(0xFFFFC58A), Color(0xFFE36A45))
}

/** 根据相机工作流模式、内置 Key 或相机类型解析封面渐变配色。 */
internal fun CameraProfile.coverColors(
    mode: CameraWorkflowMode? = parseWorkflow(configJson)?.mode,
): CoverColors = when (mode) {
    CameraWorkflowMode.AI_CREATIVE -> Cover.Ai
    CameraWorkflowMode.LOCAL_STICKER -> Cover.Sticker
    else -> when (key) {
        BuiltInCameraKey.NATIVE -> Cover.Native
        BuiltInCameraKey.CUTOUT -> Cover.Portrait
        BuiltInCameraKey.NINE_GRID -> Cover.Grid
        BuiltInCameraKey.GIF -> Cover.Gif
        else -> when (kind) {
            CameraKind.STANDARD, CameraKind.VIDEO -> Cover.Native
            CameraKind.AI -> Cover.Portrait
            CameraKind.SPLIT -> Cover.Grid
            CameraKind.GIF -> Cover.Gif
            CameraKind.EFFECT -> Cover.Custom
        }
    }
}
/** 根据相机类型或工作流模式返回代表该相机的矢量图标资源（对应 `docs/prototype/icons.png`）。 */
@DrawableRes
internal fun CameraProfile.iconRes(
    mode: CameraWorkflowMode? = parseWorkflow(configJson)?.mode,
): Int = when (mode) {
    CameraWorkflowMode.AI_CREATIVE -> R.drawable.ic_camera_ai
    CameraWorkflowMode.LOCAL_STICKER -> R.drawable.ic_camera_sticker
    else -> when (key) {
        BuiltInCameraKey.NATIVE -> R.drawable.ic_camera_standard
        BuiltInCameraKey.CUTOUT -> R.drawable.ic_camera_portrait
        BuiltInCameraKey.NINE_GRID -> R.drawable.ic_camera_grid
        BuiltInCameraKey.GIF -> R.drawable.ic_camera_gif
        else -> when (kind) {
            CameraKind.STANDARD, CameraKind.EFFECT, CameraKind.VIDEO -> R.drawable.ic_camera_standard
            CameraKind.AI -> R.drawable.ic_camera_portrait
            CameraKind.SPLIT -> R.drawable.ic_camera_grid
            CameraKind.GIF -> R.drawable.ic_camera_gif
        }
    }
}

/**
 * 铺满容器的相机封面组件：优先展示相机记录自带的预览图（未解锁相机也可借此预览效果），
 * 若无预览图则绘制相机专属渐变背景与白色图标，裁剪形状由调用方控制。
 * [iconRotation] 仅旋转图标本身使其随手机横竖保持正向；[saturation]（0..1）用于降低未解锁相机的饱和度；
 * [glyphBadge] 控制是否在预览图底部叠加小类型角标（大尺寸海报场景可关闭）。
 */
@Composable
fun CameraCover(
    camera: CameraProfile,
    modifier: Modifier = Modifier,
    iconRotation: Float = 0f,
    saturation: Float = 1f,
    glyphBadge: Boolean = true,
) {
    val coverUri = camera.previewRef
    // Plain photo cards do not need a workflow parse or fallback icon.
    val mode = remember(camera.configJson, coverUri, glyphBadge) {
        if (coverUri == null || glyphBadge) parseWorkflow(camera.configJson)?.mode else null
    }
    val colors = remember(camera.key, camera.kind, mode) { camera.coverColors(mode) }
    val iconRes = remember(camera.key, camera.kind, mode) { camera.iconRes(mode) }
    val filter = remember(saturation) {
        if (saturation >= 1f) null else ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(saturation.coerceIn(0f, 1f)) })
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        if (coverUri != null) {
            val context = LocalContext.current
            val request = remember(context, coverUri) { ImageRequest.Builder(context).data(coverUri).crossfade(false).build() }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = BiasAlignment(0f, -0.45f),
                colorFilter = filter,
                modifier = Modifier.fillMaxSize(),
            )
            if (glyphBadge) {
                // 底部叠加同色系半透明渐变遮罩，保证复杂背景图上的白色类型图标清晰可读
                Canvas(Modifier.fillMaxSize()) {
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, colors.deep.copy(alpha = 0.85f)), startY = size.height * 0.55f))
                }
                Image(
                    painterResource(iconRes),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(Color.White),
                    modifier = Modifier
                        .align(BiasAlignment(0f, 0.78f))
                        .fillMaxWidth(0.26f)
                        .fillMaxHeight(0.26f)
                        .graphicsLayer { rotationZ = iconRotation },
                )
            }
        } else {
            val light = colors.light.desaturate(saturation)
            val deep = colors.deep.desaturate(saturation)
            Canvas(Modifier.fillMaxSize()) {
                drawRect(Brush.linearGradient(listOf(light, deep), Offset.Zero, Offset(size.width, size.height)))
                // 左上角叠加微弱高光，为纯色渐变增加立体层次感
                drawCircle(
                    Brush.radialGradient(listOf(Color.White.copy(alpha = 0.35f), Color.Transparent), Offset(size.width * 0.28f, size.height * 0.22f), size.minDimension * 0.7f),
                    size.minDimension * 0.7f, Offset(size.width * 0.28f, size.height * 0.22f),
                )
            }
            Image(
                painterResource(iconRes),
                contentDescription = null,
                colorFilter = ColorFilter.tint(Color.White),
                modifier = Modifier.fillMaxSize(0.5f).graphicsLayer { rotationZ = iconRotation },
            )
        }
    }
}

/** 按指定饱和度（0..1）将颜色向灰度插值去饱和。 */
private fun Color.desaturate(saturation: Float): Color {
    if (saturation >= 1f) return this
    val gray = red * 0.299f + green * 0.587f + blue * 0.114f
    return lerp(Color(gray, gray, gray, alpha), this, saturation.coerceIn(0f, 1f))
}
