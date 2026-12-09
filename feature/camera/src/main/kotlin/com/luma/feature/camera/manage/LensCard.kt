package com.luma.feature.camera.manage

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconGlyph
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.model.camera.CameraKind
import com.luma.core.model.camera.CameraProfile
import com.luma.core.ui.camera.CameraCover
import com.luma.core.ui.localizedDescription
import com.luma.core.ui.localizedName
import com.luma.core.workflow.CameraWorkflow
import com.luma.core.workflow.CameraWorkflowMode
import com.luma.core.workflow.parseWorkflow
import com.luma.feature.camera.R

private val CardShape = RoundedCornerShape(20.dp)
private val CoverShape = RoundedCornerShape(15.dp)

/** 干净无胶带装饰的镜头卡片：展示镜头封面、格式角标、转盘序号、锁定遮罩，支持点击、双击与装卸操作。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LensCard(
    camera: CameraProfile,
    dialPosition: Int?,
    dragging: Boolean,
    onTap: () -> Unit,
    onDoubleTap: () -> Unit,
    onToggleMount: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalLumaPalette.current
    val saturation by animateFloatAsState(if (camera.isUnlocked) 1f else 0f, tween(900), label = "lensSat")
    val lift by animateFloatAsState(
        if (dragging) 1f else 0f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "lensLift",
    )
    val workflow = remember(camera.configJson) { parseWorkflow(camera.configJson) }
    val mounted = dialPosition != null

    Column(
        modifier
            .fillMaxWidth()
            .shadow(4.dp + 14.dp * lift, CardShape, clip = false, ambientColor = palette.spot, spotColor = palette.ink.copy(alpha = 0.16f))
            .clip(CardShape)
            .background(palette.card)
            .then(
                if (mounted) Modifier.border(1.5.dp, palette.accent.copy(alpha = 0.45f), CardShape)
                else Modifier,
            )
            .combinedClickable(
                onClick = onTap,
                onDoubleClick = onDoubleTap,
            )
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(0.9f)
                .clip(CoverShape),
        ) {
            CameraCover(camera, Modifier.fillMaxSize(), saturation = saturation, glyphBadge = false)
            FormatBadge(camera, workflow, Modifier.align(Alignment.TopStart).padding(7.dp))
            if (dialPosition != null) {
                MountIndexBadge(dialPosition, Modifier.align(Alignment.TopEnd).padding(7.dp))
            }
            if (!camera.isUnlocked) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.28f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        LockGlyph(Color.White, Modifier.size(16.dp))
                    }
                }
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    camera.localizedName(),
                    style = LumaType.Button.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                    color = palette.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    camera.localizedDescription().orEmpty(),
                    style = LumaType.Tiny.copy(fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.Normal),
                    color = palette.mute,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            MountToggleButton(
                unlocked = camera.isUnlocked,
                mounted = mounted,
                onClick = onToggleMount,
            )
        }
    }
}

/** 镜头处理模式角标（GIF / AI / 本地特效 / 经典）。 */
@Composable
internal fun FormatBadge(camera: CameraProfile, workflow: CameraWorkflow?, modifier: Modifier = Modifier) {
    val label = when {
        camera.kind == CameraKind.GIF || workflow?.shouldEncodeGif == true -> R.string.camera_badge_gif
        workflow?.mode == CameraWorkflowMode.AI_CREATIVE -> R.string.camera_badge_ai
        workflow?.mode == CameraWorkflowMode.LOCAL_STICKER || camera.kind == CameraKind.SPLIT || camera.key == "cutout" -> R.string.camera_badge_local
        else -> R.string.camera_type_classic
    }
    Text(
        stringResource(label),
        style = LumaType.Tiny.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp),
        color = Color.White,
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.48f), LumaShapes.Pill)
            .padding(horizontal = 7.dp, vertical = 3.dp),
    )
}

/** 镜头在快门转盘上的槽位序号徽章，第 1 位（默认镜头）带星标高亮。 */
@Composable
internal fun MountIndexBadge(position: Int, modifier: Modifier = Modifier) {
    val palette = LocalLumaPalette.current
    val isFirst = position == 1
    Text(
        if (isFirst) "★ №$position" else "№$position",
        style = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 10.sp),
        color = if (isFirst) Color.White else palette.accent,
        modifier = modifier
            .background(if (isFirst) palette.accent else Color.White.copy(alpha = 0.92f), LumaShapes.Pill)
            .padding(horizontal = 7.dp, vertical = 3.dp),
    )
}

/** 卡片右下角圆形装卸/解锁切换按钮，挂载状态变化时带弹性缩放反馈。 */
@Composable
private fun MountToggleButton(unlocked: Boolean, mounted: Boolean, onClick: () -> Unit) {
    val palette = LocalLumaPalette.current
    val label = stringResource(
        when {
            !unlocked -> R.string.camera_manage_unlock
            mounted -> R.string.camera_manage_remove
            else -> R.string.camera_manage_add
        },
    )
    val scale by animateFloatAsState(
        if (mounted) 1f else 0.92f,
        spring(dampingRatio = Spring.DampingRatioHighBouncy, stiffness = Spring.StiffnessMedium),
        label = "mountPop",
    )
    Box(
        Modifier
            .size(30.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .then(
                when {
                    !unlocked -> Modifier.background(palette.ink.copy(alpha = 0.08f))
                    mounted -> Modifier.background(palette.accent)
                    else -> Modifier.border(1.5.dp, palette.accent.copy(alpha = 0.55f), CircleShape)
                },
            )
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        when {
            !unlocked -> LockGlyph(palette.mute, Modifier.size(13.dp))
            mounted -> LumaIconGlyph(LumaIcon.Check, Color.White, size = 14.dp)
            else -> LumaIconGlyph(LumaIcon.Plus, palette.accent, size = 14.dp)
        }
    }
}

/** 手绘锁头线性图标，用于未解锁相机封面与火漆印章。 */
@Composable
internal fun LockGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val stroke = size.minDimension * 0.1f
        val bodyTop = size.height * 0.45f
        drawRoundRect(color, Offset(size.width * 0.15f, bodyTop), Size(size.width * 0.7f, size.height * 0.5f), CornerRadius(stroke * 1.5f))
        drawArc(
            color, startAngle = 180f, sweepAngle = 180f, useCenter = false,
            topLeft = Offset(size.width * 0.28f, size.height * 0.08f), size = Size(size.width * 0.44f, (bodyTop - size.height * 0.08f) * 2f),
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
    }
}
