package com.luma.feature.camera

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.viewmodel.compose.viewModel
import com.luma.core.common.LumaError
import com.luma.core.data.di.LumaGraph
import com.luma.core.designsystem.LocalBottomBarInset
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LocalLumaToast
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconGlyph
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.designsystem.glass
import com.luma.core.model.Limits
import com.luma.core.model.camera.CameraProfile
import com.luma.core.ui.R as UiR
import com.luma.core.ui.camera.CameraCover
import com.luma.core.ui.localizedDescription
import com.luma.core.ui.localizedName
import com.luma.core.ui.localizedText
import kotlinx.coroutines.delay

/** Length of the placeholder ad shown by the unlock flow until a real rewarded ad is wired in. */
private const val AD_SECONDS = 3

/**
 * The Cameras tab: a live preview of the dial, then one card per camera. Switch a camera on to put it
 * on the dial, unlock a sealed one, or press and hold a card and drag to reshuffle. Built-in and
 * custom cameras share one order.
 */
@Composable
fun CamerasScreen(graph: LumaGraph, onCreateCamera: () -> Unit) {
    val vm: CamerasViewModel = viewModel(factory = CamerasViewModel.Factory(graph))
    val ctx = LocalContext.current
    val toast = LocalLumaToast.current
    val haptics = LocalHapticFeedback.current
    val palette = LocalLumaPalette.current
    val stored by vm.cameras.collectAsState()
    var order by remember { mutableStateOf(stored) }
    var draggedId by remember { mutableStateOf<Long?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var unlocking by remember { mutableStateOf<CameraProfile?>(null) }
    var deleting by remember { mutableStateOf<CameraProfile?>(null) }
    val listState = rememberLazyListState()

    // Database changes replace the local order, except while a card is being dragged.
    LaunchedEffect(stored) { if (draggedId == null) order = stored }

    fun onFailure(error: LumaError) {
        toast.show(error.localizedText(ctx))
        order = vm.cameras.value
    }

    fun dropCard() {
        draggedId = null
        dragOffset = 0f
        val ids = order.map { it.id }
        if (ids != stored.map { it.id }) vm.reorder(ids, ::onFailure)
    }

    fun dragBy(deltaY: Float) {
        val id = draggedId ?: return
        dragOffset += deltaY
        val rows = listState.layoutInfo.visibleItemsInfo
        val current = rows.firstOrNull { it.key == id } ?: return
        val center = current.offset + current.size / 2f + dragOffset
        val target = rows.firstOrNull { it.key != id && center >= it.offset && center < it.offset + it.size } ?: return
        val from = order.indexOfFirst { it.id == id }
        val to = order.indexOfFirst { it.id == target.key }
        if (from < 0 || to < 0) return
        order = order.toMutableList().apply { add(to, removeAt(from)) }
        // The card keeps following the finger from its new slot.
        dragOffset += current.offset - target.offset
    }

    fun moveCard(id: Long, delta: Int) {
        val from = order.indexOfFirst { it.id == id }
        if (from < 0 || from + delta !in order.indices) return
        order = order.toMutableList().apply { add(from + delta, removeAt(from)) }
        dropCard()
    }

    val onDial = order.filter { it.isEnabled && it.isUnlocked }
    val customCount = order.count { it.isUserCreated }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp + LocalBottomBarInset.current),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    stringResource(R.string.camera_manage_title),
                    style = LumaType.PageTitle.copy(fontSize = 22.sp, fontWeight = FontWeight.ExtraBold),
                    color = palette.ink,
                )
                Text(stringResource(R.string.camera_manage_subtitle), style = LumaType.Caption, color = palette.mute)
            }
        }
        item(key = "dial") { DialPreview(onDial) }
        item(key = "hint") {
            Text(stringResource(R.string.camera_manage_hint), style = LumaType.Tiny, color = palette.mute)
        }
        itemsIndexed(order, key = { _, camera -> camera.id }) { index, camera ->
            val dragging = camera.id == draggedId
            CameraCard(
                camera = camera,
                applied = camera.isEnabled && camera.isUnlocked,
                canMoveUp = index > 0,
                canMoveDown = index < order.lastIndex,
                onMove = { delta -> moveCard(camera.id, delta) },
                onToggle = { applied -> vm.setApplied(camera, applied, ::onFailure) },
                onUnlock = { unlocking = camera },
                onDelete = if (camera.isUserCreated) ({ deleting = camera }) else null,
                modifier = Modifier
                    .then(if (dragging) Modifier.zIndex(1f) else Modifier)
                    .graphicsLayer {
                        if (dragging) {
                            translationY = dragOffset
                            scaleX = 1.02f
                            scaleY = 1.02f
                        }
                    }
                    .pointerInput(camera.id) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                draggedId = camera.id
                                dragOffset = 0f
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                dragBy(amount.y)
                            },
                            onDragEnd = ::dropCard,
                            onDragCancel = ::dropCard,
                        )
                    },
            )
        }
        item(key = "new") {
            NewCameraCard(customCount) {
                if (customCount >= Limits.MAX_CUSTOM_CAMERAS) toast.show(LumaError.CAMERA_LIMIT.localizedText(ctx)) else onCreateCamera()
            }
        }
    }

    unlocking?.let { camera ->
        UnlockDialog(
            camera = camera,
            onUnlocked = {
                vm.unlock(camera, ::onFailure)
                toast.show(ctx.getString(R.string.camera_unlock_done, camera.localizedName(ctx)))
                unlocking = null
            },
            onDismiss = { unlocking = null },
        )
    }

    deleting?.let { camera ->
        DeleteCameraDialog(
            camera = camera,
            onConfirm = {
                vm.delete(camera, ::onFailure)
                deleting = null
            },
            onDismiss = { deleting = null },
        )
    }
}

/** The dial as it will look on the camera page: the first camera is the one the app opens on. */
@Composable
private fun DialPreview(cameras: List<CameraProfile>) {
    val palette = LocalLumaPalette.current
    Column(
        Modifier.fillMaxWidth()
            .shadow(8.dp, LumaShapes.Sheet, clip = false, ambientColor = palette.spot, spotColor = palette.spot)
            .clip(LumaShapes.Sheet)
            .background(Brush.linearGradient(listOf(palette.nightTop, palette.nightBottom)))
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.4f), Color.White.copy(alpha = 0.05f))), LumaShapes.Sheet)
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.camera_manage_dial), style = LumaType.Button.copy(fontSize = 13.sp), color = Color.White, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.camera_manage_dial_count, cameras.size), style = LumaType.Tiny, color = Color.White.copy(alpha = 0.7f))
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            itemsIndexed(cameras, key = { _, camera -> camera.id }) { index, camera ->
                val size = if (index == 0) 46.dp else 36.dp
                CameraCover(
                    camera,
                    Modifier.animateItem().size(size).clip(LumaShapes.Circle)
                        .border(if (index == 0) 2.dp else 1.dp, Color.White.copy(alpha = if (index == 0) 0.9f else 0.35f), LumaShapes.Circle),
                )
            }
        }
    }
}

@Composable
private fun CameraCard(
    camera: CameraProfile,
    applied: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMove: (Int) -> Unit,
    onToggle: (Boolean) -> Unit,
    onUnlock: () -> Unit,
    onDelete: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val palette = LocalLumaPalette.current
    val moveUp = stringResource(R.string.camera_manage_move_up)
    val moveDown = stringResource(R.string.camera_manage_move_down)
    val coverScale by animateFloatAsState(
        if (applied) 1f else 0.88f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "coverScale",
    )
    Row(
        modifier
            .fillMaxWidth()
            .glass(LumaShapes.Make)
            .padding(horizontal = 12.dp, vertical = 9.dp)
            .semantics(mergeDescendants = true) {
                customActions = listOfNotNull(
                    if (canMoveUp) CustomAccessibilityAction(moveUp) { onMove(-1); true } else null,
                    if (canMoveDown) CustomAccessibilityAction(moveDown) { onMove(1); true } else null,
                )
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
            CameraCover(
                camera,
                Modifier.size(46.dp).graphicsLayer { scaleX = coverScale; scaleY = coverScale }
                    .clip(LumaShapes.Circle).alpha(if (camera.isUnlocked) 1f else 0.4f),
            )
            if (!camera.isUnlocked) LockGlyph(Color.White, Modifier.size(18.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(camera.localizedName(), style = LumaType.Button.copy(fontSize = 14.sp), color = palette.ink)
            camera.localizedDescription()?.let { Text(it, style = LumaType.Tiny, color = palette.mute, maxLines = 1) }
        }
        if (camera.isUnlocked) {
            Switch(
                checked = camera.isEnabled,
                onCheckedChange = onToggle,
                modifier = Modifier.scale(0.8f),
                colors = SwitchDefaults.colors(checkedTrackColor = palette.accent, checkedThumbColor = Color.White),
            )
        } else {
            Box(
                Modifier.clip(LumaShapes.Pill).background(palette.accent)
                    .clickable(role = Role.Button, onClick = onUnlock)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) { Text(stringResource(R.string.camera_manage_unlock), style = LumaType.Tiny, color = Color.White) }
        }
        if (onDelete != null) {
            val description = stringResource(R.string.camera_manage_delete, camera.localizedName())
            Box(
                Modifier.size(28.dp).clip(LumaShapes.Circle)
                    .clickable(role = Role.Button, onClick = onDelete)
                    .semantics { contentDescription = description },
                contentAlignment = Alignment.Center,
            ) { LumaIconGlyph(LumaIcon.Close, palette.mute, size = 16.dp) }
        }
    }
}

@Composable
private fun NewCameraCard(customCount: Int, onClick: () -> Unit) {
    val palette = LocalLumaPalette.current
    Row(
        Modifier.fillMaxWidth()
            .clip(LumaShapes.Make)
            .border(1.5.dp, palette.accent.copy(alpha = 0.35f), LumaShapes.Make)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(46.dp).background(palette.accent.copy(alpha = 0.12f), LumaShapes.Circle), contentAlignment = Alignment.Center) {
            Text("+", style = LumaType.CamName.copy(fontSize = 22.sp), color = palette.accent)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(stringResource(UiR.string.camera_add_name), style = LumaType.Button.copy(fontSize = 14.sp), color = palette.ink)
            Text(stringResource(UiR.string.camera_add_desc), style = LumaType.Tiny, color = palette.mute)
        }
        Text(stringResource(R.string.camera_manage_custom_count, customCount, Limits.MAX_CUSTOM_CAMERAS), style = LumaType.Tiny, color = palette.mute)
    }
}

@Composable
private fun LockGlyph(color: Color, modifier: Modifier = Modifier) {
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

/** Stand-in for a rewarded ad: counts down, then reports the unlock. */
@Composable
private fun UnlockDialog(camera: CameraProfile, onUnlocked: () -> Unit, onDismiss: () -> Unit) {
    var playing by remember { mutableStateOf(false) }
    var remaining by remember { mutableIntStateOf(AD_SECONDS) }
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        for (second in AD_SECONDS downTo 1) {
            remaining = second
            delay(1000)
        }
        onUnlocked()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.camera_unlock_title, camera.localizedName())) },
        text = {
            Text(if (playing) stringResource(R.string.camera_unlock_playing, remaining) else stringResource(R.string.camera_unlock_message))
        },
        confirmButton = {
            TextButton(onClick = { playing = true }, enabled = !playing) { Text(stringResource(R.string.camera_unlock_watch)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.action_cancel)) } },
    )
}

@Composable
private fun DeleteCameraDialog(camera: CameraProfile, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.camera_delete_title, camera.localizedName())) },
        text = { Text(stringResource(R.string.camera_delete_message)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.camera_delete_confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.action_cancel)) } },
    )
}
