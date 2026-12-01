package com.luma.core.ui.camera

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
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
 * Full-bleed dial cover: a soft gradient in the camera's colour with a white glyph, clipped to a circle
 * by the caller. [iconRotation] turns only the glyph, so it stays upright when the phone is held sideways.
 */
@Composable
fun CameraCover(camera: CameraProfile, modifier: Modifier = Modifier, iconRotation: Float = 0f) {
    val mode = remember(camera.configJson) { parseWorkflow(camera.configJson)?.mode }
    val colors = remember(camera.key, camera.kind, mode) { camera.coverColors(mode) }
    val iconRes = remember(camera.key, camera.kind, mode) { camera.iconRes(mode) }
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Brush.linearGradient(listOf(colors.light, colors.deep), Offset.Zero, Offset(size.width, size.height)))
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

/** Dial slot that opens the custom-camera flow: a frosted plate with a white plus. */
@Composable
internal fun AddCover(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val u = size.minDimension
        drawRect(Brush.linearGradient(listOf(Color(0xFF5B6B7A), Color(0xFF2B3742)), Offset.Zero, Offset(size.width, size.height)))
        drawCircle(
            Brush.radialGradient(listOf(Color.White.copy(alpha = 0.28f), Color.Transparent), Offset(u * 0.28f, u * 0.22f), u * 0.7f),
            u * 0.7f, Offset(u * 0.28f, u * 0.22f),
        )
        val arm = u * 0.17f
        val w = u * 0.07f
        drawLine(Color.White, center + Offset(-arm, 0f), center + Offset(arm, 0f), w, StrokeCap.Round)
        drawLine(Color.White, center + Offset(0f, -arm), center + Offset(0f, arm), w, StrokeCap.Round)
    }
}
