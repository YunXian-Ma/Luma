package com.luma.feature.camera.manage

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.model.camera.CameraProfile
import com.luma.core.ui.camera.CameraCover
import com.luma.core.ui.localizedDescription
import com.luma.core.ui.localizedName
import com.luma.feature.camera.R
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

private const val AD_SECONDS = 3
private val SealRed = Color(0xFFD8453B)
private val SealDeep = Color(0xFF9E2A24)

/**
 * 镜头详情弹窗：展示镜头大图、名称、说明，并提供“设为默认”与“装上/卸下转盘”快捷操作。
 */
@Composable
internal fun LensDetailDialog(
    camera: CameraProfile,
    dialPosition: Int?,
    onDismiss: () -> Unit,
    onToggleMount: () -> Unit,
    onMakeDefault: () -> Unit,
) {
    val palette = LocalLumaPalette.current
    val mounted = dialPosition != null
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .width(300.dp)
                .shadow(24.dp, RoundedCornerShape(26.dp), clip = false)
                .background(palette.card, RoundedCornerShape(26.dp))
                .padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.92f)
                    .clip(RoundedCornerShape(18.dp)),
            ) {
                CameraCover(camera, Modifier.fillMaxSize(), glyphBadge = false)
                if (dialPosition != null) {
                    MountIndexBadge(dialPosition, Modifier.align(Alignment.TopEnd).padding(10.dp))
                }
            }
            Text(
                camera.localizedName(),
                style = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Black, fontSize = 22.sp),
                color = palette.ink,
                modifier = Modifier.padding(top = 14.dp),
            )
            Text(
                camera.localizedDescription().orEmpty(),
                style = LumaType.Caption,
                color = palette.mute,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp, start = 8.dp, end = 8.dp),
            )
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (dialPosition != 1) {
                    Box(
                        Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(LumaShapes.Pill)
                            .border(1.dp, palette.accent, LumaShapes.Pill)
                            .clickable(role = Role.Button, onClick = onMakeDefault),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            stringResource(R.string.camera_dock_set_default),
                            style = LumaType.Button.copy(fontSize = 13.sp),
                            color = palette.accent,
                        )
                    }
                }
                Box(
                    Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(LumaShapes.Pill)
                        .background(if (mounted) palette.ink.copy(alpha = 0.08f) else palette.accent)
                        .clickable(role = Role.Button, onClick = onToggleMount),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(if (mounted) R.string.camera_detail_unmount else R.string.camera_detail_mount),
                        style = LumaType.Button.copy(fontSize = 13.sp),
                        color = if (mounted) palette.ink else Color.White,
                    )
                }
            }
        }
    }
}

/**
 * 相机包解锁弹窗：播放 3 秒模拟解锁进度动画（封面从灰阶逐渐恢复色彩、火漆印章放大淡出），
 * 随后触发异步下载/解锁回调。
 */
@Composable
internal fun UnlockDialog(
    camera: CameraProfile,
    isDownloading: Boolean,
    onUnlocked: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalLumaPalette.current
    var playing by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        progress.animateTo(1f, tween(AD_SECONDS * 1000, easing = LinearEasing))
        onUnlocked()
    }
    val busy = playing || isDownloading
    val remaining = ceil((1f - progress.value) * AD_SECONDS).toInt().coerceAtLeast(1)
    Dialog(onDismissRequest = { if (!isDownloading) onDismiss() }) {
        Column(
            Modifier.width(300.dp)
                .shadow(24.dp, RoundedCornerShape(26.dp), clip = false)
                .background(palette.card, RoundedCornerShape(26.dp))
                .padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.fillMaxWidth().aspectRatio(0.86f).clip(RoundedCornerShape(16.dp))) {
                CameraCover(camera, Modifier.fillMaxSize(), saturation = progress.value, glyphBadge = false)
                if (progress.value < 1f) {
                    WaxSeal(
                        stringResource(R.string.camera_manage_unlock),
                        Modifier.align(Alignment.Center).graphicsLayer {
                            alpha = 1f - progress.value
                            val scale = 1f + progress.value * 0.6f
                            scaleX = scale
                            scaleY = scale
                        },
                    )
                }
                Box(
                    Modifier.align(Alignment.BottomStart).fillMaxWidth(progress.value).height(4.dp)
                        .background(Brush.horizontalGradient(listOf(palette.accent, Color(0xFFE2A93B)))),
                )
            }
            Text(
                stringResource(R.string.camera_unlock_title, camera.localizedName()),
                style = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Black, fontSize = 20.sp),
                color = palette.ink,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 14.dp),
            )
            Text(
                when {
                    isDownloading -> stringResource(R.string.camera_unlock_downloading)
                    playing -> stringResource(R.string.camera_unlock_playing, remaining)
                    else -> camera.localizedDescription() ?: stringResource(R.string.camera_unlock_message)
                },
                style = LumaType.Caption,
                color = palette.mute,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp, start = 8.dp, end = 8.dp),
            )
            Spacer(Modifier.height(16.dp))
            Box(
                Modifier.fillMaxWidth().height(44.dp).clip(LumaShapes.Pill)
                    .background(Brush.horizontalGradient(listOf(palette.accent, palette.nightTop)))
                    .alpha(if (busy) 0.5f else 1f)
                    .clickable(enabled = !busy, role = Role.Button) { playing = true },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    when {
                        isDownloading -> stringResource(R.string.camera_unlock_downloading)
                        playing -> stringResource(R.string.camera_unlock_playing, remaining)
                        else -> stringResource(R.string.camera_unlock_watch)
                    },
                    style = LumaType.Button,
                    color = Color.White,
                )
            }
            if (!busy) {
                Text(
                    stringResource(R.string.camera_unlock_later),
                    style = LumaType.Caption,
                    color = palette.mute,
                    modifier = Modifier.padding(top = 10.dp, bottom = 4.dp).clickable(onClick = onDismiss),
                )
            }
        }
    }
}

/** 齿轮花边红蜡火漆印章图形，用于未解锁相机的解锁仪式感提示。 */
@Composable
private fun WaxSeal(label: String, modifier: Modifier = Modifier) {
    Box(modifier.size(64.dp).graphicsLayer { rotationZ = -12f }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2f
            val bumps = 14
            val path = Path()
            for (i in 0 until bumps * 2) {
                val angle = Math.PI * i / bumps
                val r = if (i % 2 == 0) radius else radius * 0.9f
                val point = Offset(center.x + (r * cos(angle)).toFloat(), center.y + (r * sin(angle)).toFloat())
                if (i == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
            }
            path.close()
            drawPath(path, Brush.radialGradient(listOf(SealRed, SealDeep), center = center.copy(y = center.y * 0.8f), radius = radius))
            drawCircle(Color.White.copy(alpha = 0.3f), radius * 0.66f, center, style = Stroke(radius * 0.05f))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            LockGlyph(Color.White, Modifier.size(15.dp))
            Text(label, style = LumaType.Tiny.copy(fontSize = 9.sp, fontWeight = FontWeight.Black), color = Color.White)
        }
    }
}
