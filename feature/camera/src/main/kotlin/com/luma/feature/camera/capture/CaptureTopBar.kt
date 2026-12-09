package com.luma.feature.camera.capture

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luma.core.designsystem.BusyBadge
import com.luma.core.designsystem.GenieBox
import com.luma.core.designsystem.GenieState
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconButton
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.designsystem.NewBadge
import com.luma.core.model.work.GalleryBadge
import com.luma.feature.camera.R

/**
 * 拍摄页顶部工具栏：左侧为带角标和 Genie 动画落点坐标追踪的相册入口，右侧为相机设置按钮。
 */
@Composable
internal fun CaptureTopBar(
    topOffset: Dp,
    uprightRotation: Float,
    badge: GalleryBadge,
    genie: GenieState,
    onOpenGallery: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Row(
        Modifier
            .statusBarsPadding()
            .padding(top = topOffset)
            .fillMaxWidth()
            .height(40.dp)
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .graphicsLayer {
                    rotationZ = uprightRotation
                    scaleX = genie.targetScale
                    scaleY = genie.targetScale
                }
                // 持续上报相册图标在根坐标系下的位置，作为 Genie 动画终点
                .onGloballyPositioned { coords ->
                    coords.boundsInRoot().let { b ->
                        genie.target = GenieBox(b.left, b.top, b.width, b.height)
                    }
                },
        ) {
            LumaIconButton(LumaIcon.Photo, stringResource(R.string.camera_gallery), onOpenGallery)
            when {
                badge.processing > 0 -> BusyBadge(Modifier.align(Alignment.TopEnd).offset(6.dp, (-4).dp), badgeSize = 18.dp)
                badge.unseen > 0 -> NewBadge(Modifier.align(Alignment.TopEnd).offset(10.dp, (-8).dp), badgeSize = 26.dp)
            }
        }
        LumaIconButton(
            icon = LumaIcon.Settings,
            description = stringResource(R.string.camera_settings_title),
            onClick = onOpenSettings,
            modifier = Modifier.graphicsLayer { rotationZ = uprightRotation },
        )
    }
}

/** 定时拍摄倒计时居中提示胶囊，点击可随时取消倒计时。 */
@Composable
internal fun CountdownOverlay(
    countdown: Int,
    uprightRotation: Float,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .graphicsLayer { rotationZ = uprightRotation }
            .clip(LumaShapes.Circle)
            .background(Color.Black.copy(alpha = 0.68f))
            .clickable(
                onClickLabel = stringResource(R.string.camera_countdown_cancel, countdown),
                onClick = onCancel,
            )
            .padding(horizontal = 24.dp, vertical = 14.dp),
    ) {
        Text(countdown.toString(), style = LumaType.CamName, color = Color.White)
    }
}
