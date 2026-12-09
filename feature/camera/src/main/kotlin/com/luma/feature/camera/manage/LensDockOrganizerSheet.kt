package com.luma.feature.camera.manage

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.model.camera.CameraProfile
import com.luma.core.ui.camera.CameraCover
import com.luma.core.ui.localizedName
import com.luma.feature.camera.R

/**
 * 镜头底座整理底部抽屉：支持长按拖拽重排已挂载镜头顺序、一键星标设为默认镜头或从转盘卸下。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LensDockOrganizerSheet(
    allCameras: List<CameraProfile>,
    onDial: List<CameraProfile>,
    onDismiss: () -> Unit,
    onReorder: (List<CameraProfile>) -> Unit,
    onMakeDefault: (CameraProfile) -> Unit,
    onRemove: (CameraProfile) -> Unit,
) {
    val palette = LocalLumaPalette.current
    val haptics = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var localOrder by remember(allCameras) { mutableStateOf(allCameras) }
    var draggedId by remember { mutableStateOf<Long?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    val gridState = rememberLazyGridState()

    val mounted = remember(localOrder) { localOrder.filter { it.isEnabled && it.isUnlocked } }

    // 根据当前拖拽偏移量命中目标网格项，实时交换 localOrder 并补偿偏移防止卡片跳动
    fun dragBy(delta: Offset) {
        val id = draggedId ?: return
        dragOffset += delta
        val visible = gridState.layoutInfo.visibleItemsInfo
        val current = visible.firstOrNull { it.key == id } ?: return
        val center = Offset(
            current.offset.x + current.size.width / 2f + dragOffset.x,
            current.offset.y + current.size.height / 2f + dragOffset.y,
        )
        val target = visible.firstOrNull { info ->
            info.key is Long && info.key != id &&
                center.x >= info.offset.x && center.x < info.offset.x + info.size.width &&
                center.y >= info.offset.y && center.y < info.offset.y + info.size.height
        } ?: return
        val from = localOrder.indexOfFirst { it.id == id }
        val to = localOrder.indexOfFirst { it.id == target.key }
        if (from < 0 || to < 0) return
        localOrder = localOrder.toMutableList().apply { add(to, removeAt(from)) }
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        dragOffset += Offset((current.offset.x - target.offset.x).toFloat(), (current.offset.y - target.offset.y).toFloat())
    }

    // 结束拖拽时，若顺序发生变化则通知外部持久化
    fun finishDrag() {
        draggedId = null
        dragOffset = Offset.Zero
        if (localOrder.map { it.id } != allCameras.map { it.id }) {
            onReorder(localOrder)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.card,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        stringResource(R.string.camera_dock_title),
                        style = LumaType.PageTitle.copy(fontSize = 22.sp, fontWeight = FontWeight.Black),
                        color = palette.ink,
                    )
                    Text(
                        stringResource(R.string.camera_dock_sheet_subtitle),
                        style = LumaType.Tiny,
                        color = palette.mute,
                    )
                }
                Text(
                    stringResource(R.string.camera_manage_dial_count, onDial.size),
                    style = LumaType.Tiny.copy(fontWeight = FontWeight.Bold),
                    color = palette.accent,
                    modifier = Modifier
                        .background(palette.accent.copy(alpha = 0.12f), LumaShapes.Pill)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                state = gridState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
            ) {
                itemsIndexed(mounted, key = { _, cam -> cam.id }) { index, cam ->
                    val isDragging = cam.id == draggedId
                    val isFirst = index == 0
                    Column(
                        Modifier
                            .then(if (isDragging) Modifier.zIndex(2f) else Modifier.animateItem())
                            .graphicsLayer {
                                if (isDragging) {
                                    translationX = dragOffset.x
                                    translationY = dragOffset.y
                                    scaleX = 1.06f
                                    scaleY = 1.06f
                                }
                            }
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.background)
                            .border(
                                width = if (isFirst) 1.5.dp else 1.dp,
                                color = if (isFirst) palette.accent else palette.ink.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(16.dp),
                            )
                            .pointerInput(cam.id) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        draggedId = cam.id
                                        dragOffset = Offset.Zero
                                    },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        dragBy(amount)
                                    },
                                    onDragEnd = ::finishDrag,
                                    onDragCancel = ::finishDrag,
                                )
                            }
                            .padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(Modifier.fillMaxWidth()) {
                            Text(
                                if (isFirst) stringResource(R.string.camera_dock_default_badge) else "#${index + 1}",
                                style = LumaType.Tiny.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                color = if (isFirst) palette.accent else palette.mute,
                                modifier = Modifier.align(Alignment.CenterStart),
                            )
                            Row(Modifier.align(Alignment.CenterEnd), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (!isFirst) {
                                    Text(
                                        "★",
                                        style = LumaType.Tiny.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                        color = LumaColors.Brass,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable(role = Role.Button) { onMakeDefault(cam) }
                                            .padding(horizontal = 4.dp),
                                    )
                                }
                                Text(
                                    "×",
                                    style = LumaType.Tiny.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                                    color = palette.mute,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable(role = Role.Button) { onRemove(cam) }
                                        .padding(horizontal = 4.dp),
                                )
                            }
                        }
                        CameraCover(
                            cam,
                            Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .border(1.5.dp, if (isFirst) palette.accent else Color.Transparent, CircleShape),
                        )
                        Text(
                            cam.localizedName(),
                            style = LumaType.Tiny.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                            color = palette.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
