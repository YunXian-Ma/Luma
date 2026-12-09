package com.luma.feature.camera.manage

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.model.camera.CameraProfile
import com.luma.core.ui.camera.CameraCover
import com.luma.feature.camera.R

private val DockShape = RoundedCornerShape(28.dp)

/**
 * 底部悬浮半透明镜头底座（Lens Dock）：
 * 展示当前已装入快门转盘的镜头缩略图，兼作拖拽放置目标，点击可打开完整排序整理面板。
 */
@Composable
internal fun FloatingLensDock(
    cameras: List<CameraProfile>,
    dropHighlight: Boolean,
    dropLabel: String,
    onBoundsChanged: (Rect) -> Unit,
    onSlotCenterChanged: (Long, Float) -> Unit,
    onOpenOrganizer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalLumaPalette.current
    val dockScale by animateFloatAsState(
        if (dropHighlight) 1.03f else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "dockScale",
    )
    Row(
        modifier
            .fillMaxWidth()
            .onGloballyPositioned { onBoundsChanged(it.boundsInRoot()) }
            .graphicsLayer { scaleX = dockScale; scaleY = dockScale }
            .shadow(16.dp, DockShape, clip = false, ambientColor = palette.spot, spotColor = palette.ink.copy(alpha = 0.35f))
            .clip(DockShape)
            .background(Brush.linearGradient(listOf(palette.nightTop.copy(alpha = 0.94f), palette.nightBottom.copy(alpha = 0.96f))))
            .border(
                width = if (dropHighlight) 2.dp else 1.dp,
                color = if (dropHighlight) LumaColors.Brass else Color.White.copy(alpha = 0.14f),
                shape = DockShape,
            )
            .clickable(role = Role.Button, onClick = onOpenOrganizer)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AnimatedVisibility(visible = dropHighlight, enter = fadeIn(), exit = fadeOut()) {
            Text(
                dropLabel,
                style = LumaType.Button.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                color = LumaColors.Brass,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            )
        }
        if (!dropHighlight) {
            LazyRow(
                Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                itemsIndexed(cameras, key = { _, cam -> cam.id }) { index, cam ->
                    val first = index == 0
                    // 首位为默认镜头，略大并以黄铜色外框突出显示
                    CameraCover(
                        cam,
                        Modifier
                            .size(if (first) 40.dp else 34.dp)
                            // 上报每个槽位中心 X 坐标，用于计算拖拽插入位置
                            .onGloballyPositioned { coords ->
                                val b = coords.boundsInRoot()
                                onSlotCenterChanged(cam.id, (b.left + b.right) / 2f)
                            }
                            .clip(CircleShape)
                            .border(
                                width = if (first) 2.dp else 1.dp,
                                color = if (first) LumaColors.Brass else Color.White.copy(alpha = 0.4f),
                                shape = CircleShape,
                            ),
                    )
                }
            }
            Row(
                Modifier
                    .clip(LumaShapes.Pill)
                    .background(Color.White.copy(alpha = 0.14f))
                    .padding(horizontal = 11.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    "${cameras.size}",
                    style = LumaType.Tiny.copy(fontWeight = FontWeight.Bold),
                    color = LumaColors.Brass,
                )
                Text(
                    stringResource(R.string.camera_dock_organize),
                    style = LumaType.Tiny.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                )
            }
        }
    }
}
