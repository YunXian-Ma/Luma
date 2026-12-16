package com.luma.feature.camera.manage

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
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
