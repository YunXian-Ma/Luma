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
import coil3.compose.AsyncImage
import com.luma.core.model.camera.BuiltInCameraKey
import com.luma.core.model.camera.CameraKind
import com.luma.core.model.camera.CameraProfile
import com.luma.core.ui.R
import com.luma.core.workflow.CameraWorkflowMode
import com.luma.core.workflow.parseWorkflow

/** Two-stop gradient behind a camera's glyph; [deep] also tints the glyph on the shutter. */
internal data class CoverColors(val light: Color, val deep: Color)

internal object Cover {
    val Native = CoverColors(Color(0xFF63D6C0), Color(0xFF1F8F86))
    val Portrait = CoverColors(Color(0xFFB69CFF), Color(0xFF6A4FE0))
    val Grid = CoverColors(Color(0xFFFFC46B), Color(0xFFF2762E))
    val Gif = CoverColors(Color(0xFFFF9EC4), Color(0xFFE5416F))
    val Custom = CoverColors(Color(0xFF7DB7FF), Color(0xFF2F6BE0))
    val Ai = CoverColors(Color(0xFFC1A7FF), Color(0xFF6950D8))
    val Sticker = CoverColors(Color(0xFFFFC58A), Color(0xFFE36A45))
}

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
/** The glyph that stands for a camera: the four icons of docs/prototype/icons.png. */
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
 * Full-bleed camera artwork: the record's preview image (so even locked cameras tease their result) or a
 * soft gradient in the camera's colour with a white glyph, clipped by the caller. [iconRotation] turns only
 * the glyph so it stays upright when the phone is held sideways; [saturation] 0..1 drains the colour (locked
 * cameras); [glyphBadge] adds the small type glyph over preview images, which large posters leave out.
 */
@Composable
fun CameraCover(
    camera: CameraProfile,
    modifier: Modifier = Modifier,
    iconRotation: Float = 0f,
    saturation: Float = 1f,
    glyphBadge: Boolean = true,
) {
    val mode = remember(camera.configJson) { parseWorkflow(camera.configJson)?.mode }
    val colors = remember(camera.key, camera.kind, mode) { camera.coverColors(mode) }
    val iconRes = remember(camera.key, camera.kind, mode) { camera.iconRes(mode) }
    val filter = remember(saturation) {
        if (saturation >= 1f) null else ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(saturation.coerceIn(0f, 1f)) })
    }
    val coverUri = camera.previewRef
    Box(modifier, contentAlignment = Alignment.Center) {
        if (coverUri != null) {
            AsyncImage(
                model = coverUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = BiasAlignment(0f, -0.45f),
                colorFilter = filter,
                modifier = Modifier.fillMaxSize(),
            )
            if (glyphBadge) {
                // A tinted floor keeps the small type glyph readable over busy artwork.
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
                // A faint highlight in the top-left corner gives the flat colour some depth.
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

private fun Color.desaturate(saturation: Float): Color {
    if (saturation >= 1f) return this
    val gray = red * 0.299f + green * 0.587f + blue * 0.114f
    return lerp(Color(gray, gray, gray, alpha), this, saturation.coerceIn(0f, 1f))
}
