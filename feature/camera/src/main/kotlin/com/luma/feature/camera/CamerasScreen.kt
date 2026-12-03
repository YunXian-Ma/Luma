package com.luma.feature.camera

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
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
import com.luma.core.model.camera.CameraProfile
import com.luma.core.ui.camera.CameraCover
import com.luma.core.ui.localizedDescription
import com.luma.core.ui.localizedName
import com.luma.core.ui.localizedText
import com.luma.core.workflow.CameraWorkflow
import com.luma.core.workflow.CameraWorkflowMode
import com.luma.core.workflow.parseWorkflow
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

/** Length of the placeholder ad shown by the unlock flow until a real rewarded ad is wired in. */
private const val AD_SECONDS = 3

private val PrintShape = RoundedCornerShape(16.dp)
private val PhotoShape = RoundedCornerShape(11.dp)
private val SealRed = Color(0xFFD8453B)
private val SealDeep = Color(0xFF9E2A24)

/** Washi-tape colours; each print picks one from its id, so the wall looks hand-hung but never reshuffles. */
private val TapeColors = listOf(
    Color(0xD9F6E7B0), Color(0xD9BFE8DC), Color(0xD9F8CFC0), Color(0xD9D9CCF5), Color(0xD9CFE3F7),
)

/**
 * The Cameras tab, laid out as a small museum: a film-strip preview of the dial, then every camera as a
 * polaroid taped to the wall. Sealed cameras hang in black and white until unlocked; tap + to hang one on
 * the dial, or hold a print and drag it to a new spot.
 */
@Composable
fun CamerasScreen(graph: LumaGraph) {
    val vm: CamerasViewModel = viewModel(factory = CamerasViewModel.Factory(graph))
    val ctx = LocalContext.current
    val toast = LocalLumaToast.current
    val haptics = LocalHapticFeedback.current
    val palette = LocalLumaPalette.current
    val stored by vm.cameras.collectAsState()
    var order by remember { mutableStateOf(stored) }
    var draggedId by remember { mutableStateOf<Long?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var unlocking by remember { mutableStateOf<CameraProfile?>(null) }
    var downloadingCameraId by remember { mutableStateOf<Long?>(null) }
    val gridState = rememberLazyGridState()

    // Database changes replace the local order, except while a print is being dragged.
    LaunchedEffect(stored) { if (draggedId == null) order = stored }

    fun onFailure(error: LumaError) {
        toast.show(error.localizedText(ctx))
        order = vm.cameras.value
    }

    fun dropPrint() {
        draggedId = null
        dragOffset = Offset.Zero
        val ids = order.map { it.id }
        if (ids != stored.map { it.id }) vm.reorder(ids, ::onFailure)
    }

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
        val from = order.indexOfFirst { it.id == id }
        val to = order.indexOfFirst { it.id == target.key }
        if (from < 0 || to < 0) return
        order = order.toMutableList().apply { add(to, removeAt(from)) }
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        // The print keeps following the finger from its new slot.
        dragOffset += Offset((current.offset.x - target.offset.x).toFloat(), (current.offset.y - target.offset.y).toFloat())
    }

    fun movePrint(id: Long, delta: Int) {
        val from = order.indexOfFirst { it.id == id }
        if (from < 0 || from + delta !in order.indices) return
        order = order.toMutableList().apply { add(from + delta, removeAt(from)) }
        dropPrint()
    }

    val onDial = order.filter { it.isEnabled && it.isUnlocked }
    val dialPositions = onDial.withIndex().associate { (index, camera) -> camera.id to index + 1 }
    val full: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        state = gridState,
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 24.dp + LocalBottomBarInset.current),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(key = "header", span = full) {
            MuseumHeader(onDial = onDial.size, owned = order.count { it.isUnlocked }, total = order.size)
        }
        item(key = "dial", span = full) { DialStrip(onDial) }
        item(key = "hint", span = full) {
            Text(
                stringResource(R.string.camera_manage_hint),
                style = LumaType.Tiny,
                color = palette.mute,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }
        itemsIndexed(order, key = { _, camera -> camera.id }) { index, camera ->
            val dragging = camera.id == draggedId
            CameraPrint(
                camera = camera,
                dialPosition = dialPositions[camera.id],
                dragging = dragging,
                canMoveUp = index > 0,
                canMoveDown = index < order.lastIndex,
                onMove = { delta -> movePrint(camera.id, delta) },
                onToggle = { vm.setApplied(camera, !camera.isEnabled, ::onFailure) },
                onUnlock = { unlocking = camera },
                modifier = Modifier
                    .then(if (dragging) Modifier.zIndex(1f) else Modifier.animateItem())
                    .graphicsLayer {
                        if (dragging) {
                            translationX = dragOffset.x
                            translationY = dragOffset.y
                        }
                    }
                    .pointerInput(camera.id) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                draggedId = camera.id
                                dragOffset = Offset.Zero
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                dragBy(amount)
                            },
                            onDragEnd = ::dropPrint,
                            onDragCancel = ::dropPrint,
                        )
                    },
            )
        }
    }

    unlocking?.let { camera ->
        UnlockDialog(
            camera = camera,
            isDownloading = downloadingCameraId == camera.id,
            onUnlocked = {
                downloadingCameraId = camera.id
                vm.unlock(
                    camera = camera,
                    onFailure = { error ->
                        downloadingCameraId = null
                        unlocking = null
                        onFailure(error)
                    },
                    onSuccess = {
                        downloadingCameraId = null
                        toast.show(ctx.getString(R.string.camera_unlock_done, camera.localizedName(ctx)))
                        unlocking = null
                    },
                )
            },
            onDismiss = {
                downloadingCameraId = null
                unlocking = null
            },
        )
    }
}

@Composable
private fun MuseumHeader(onDial: Int, owned: Int, total: Int) {
    val palette = LocalLumaPalette.current
    Column(Modifier.padding(top = 10.dp, start = 2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(R.string.camera_manage_overline),
            style = LumaType.Tiny.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.4.sp),
            color = palette.accent,
        )
        Text(
            stringResource(R.string.camera_manage_title),
            style = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Black, fontSize = 34.sp, lineHeight = 38.sp),
            color = palette.ink,
        )
        Text(stringResource(R.string.camera_manage_subtitle), style = LumaType.Caption, color = palette.mute)
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatChip(stringResource(R.string.camera_manage_stat_dial, onDial), palette.accent)
            StatChip(stringResource(R.string.camera_manage_stat_owned, owned, total), Color(0xFFE2A93B))
            if (total > owned) StatChip(stringResource(R.string.camera_manage_stat_sealed, total - owned), SealRed)
        }
    }
}

@Composable
private fun StatChip(text: String, dot: Color) {
    val palette = LocalLumaPalette.current
    Row(
        Modifier.shadow(3.dp, LumaShapes.Pill, clip = false, ambientColor = palette.spot, spotColor = palette.spot)
            .background(palette.card, LumaShapes.Pill)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(6.dp).background(dot, LumaShapes.Circle))
        Text(text, style = LumaType.Tiny, color = palette.ink)
    }
}

/** The dial as a strip of film: the first frame is the camera the app opens on. */
@Composable
private fun DialStrip(cameras: List<CameraProfile>) {
    val palette = LocalLumaPalette.current
    Column(
        Modifier.fillMaxWidth()
            .shadow(12.dp, LumaShapes.Sheet, clip = false, ambientColor = palette.spot, spotColor = palette.ink.copy(alpha = 0.3f))
            .clip(LumaShapes.Sheet)
            .background(Brush.linearGradient(listOf(palette.nightTop, palette.nightBottom)))
            .drawBehind {
                // Sprocket holes along both edges.
                val hole = Size(7.dp.toPx(), 4.dp.toPx())
                val step = 15.dp.toPx()
                var x = 9.dp.toPx()
                while (x < size.width - hole.width) {
                    listOf(6.dp.toPx(), size.height - 6.dp.toPx() - hole.height).forEach { y ->
                        drawRoundRect(Color.White.copy(alpha = 0.16f), Offset(x, y), hole, CornerRadius(1.5.dp.toPx()))
                    }
                    x += step
                }
            }
            .padding(top = 20.dp, bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.camera_manage_dial),
                style = LumaType.Button.copy(fontSize = 13.sp, letterSpacing = 1.sp),
                color = Color.White,
                modifier = Modifier.weight(1f),
            )
            Text(stringResource(R.string.camera_manage_dial_count, cameras.size), style = LumaType.Tiny, color = Color.White.copy(alpha = 0.7f))
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            itemsIndexed(cameras, key = { _, camera -> camera.id }) { index, camera ->
                val first = index == 0
                Column(Modifier.animateItem(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    CameraCover(
                        camera,
                        Modifier.size(if (first) 56.dp else 44.dp).clip(LumaShapes.Circle)
                            .border(if (first) 2.5.dp else 1.dp, Color.White.copy(alpha = if (first) 0.95f else 0.35f), LumaShapes.Circle),
                    )
                    if (first) {
                        Text(
                            stringResource(R.string.camera_manage_dial_first),
                            style = LumaType.Tiny.copy(fontSize = 9.sp),
                            color = Color.White.copy(alpha = 0.85f),
                        )
                    }
                }
            }
        }
    }
}

/** One camera as a taped polaroid: artwork on top, name and dial toggle on the paper below. */
@Composable
private fun CameraPrint(
    camera: CameraProfile,
    dialPosition: Int?,
    dragging: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMove: (Int) -> Unit,
    onToggle: () -> Unit,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalLumaPalette.current
    val moveUp = stringResource(R.string.camera_manage_move_up)
    val moveDown = stringResource(R.string.camera_manage_move_down)
    val saturation by animateFloatAsState(if (camera.isUnlocked) 1f else 0f, tween(1200), label = "printColour")
    val lift by animateFloatAsState(
        if (dragging) 1f else 0f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "printLift",
    )
    val tilt = remember(camera.id) { ((camera.id * 37 % 7).toInt() - 3) * 0.55f }
    val tape = remember(camera.id) { TapeColors[(camera.id % TapeColors.size).toInt()] }
    val workflow = remember(camera.configJson) { parseWorkflow(camera.configJson) }
    Box(
        modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            customActions = listOfNotNull(
                if (canMoveUp) CustomAccessibilityAction(moveUp) { onMove(-1); true } else null,
                if (canMoveDown) CustomAccessibilityAction(moveDown) { onMove(1); true } else null,
            )
        },
    ) {
        Column(
            Modifier.padding(top = 9.dp)
                .graphicsLayer {
                    rotationZ = tilt * (1f - lift)
                    val scale = 1f + 0.06f * lift
                    scaleX = scale
                    scaleY = scale
                }
                .shadow(5.dp + 16.dp * lift, PrintShape, clip = false, ambientColor = palette.spot, spotColor = palette.ink.copy(alpha = 0.22f))
                .background(palette.card, PrintShape)
                .then(if (camera.isUnlocked) Modifier else Modifier.clip(PrintShape).clickable(role = Role.Button, onClick = onUnlock))
                .padding(7.dp),
        ) {
            Box(Modifier.fillMaxWidth().aspectRatio(0.8f).clip(PhotoShape)) {
                CameraCover(camera, Modifier.fillMaxSize(), saturation = saturation, glyphBadge = false)
                TypeChip(workflow, Modifier.align(Alignment.TopStart).padding(7.dp))
                if (dialPosition != null) DialNumber(dialPosition, Modifier.align(Alignment.TopEnd).padding(7.dp))
                if (!camera.isUnlocked) {
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.12f)))
                    WaxSeal(stringResource(R.string.camera_manage_unlock), Modifier.align(Alignment.Center))
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 3.dp, end = 1.dp, top = 9.dp, bottom = 2.dp),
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
                        minLines = 2,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (camera.isUnlocked) DialToggle(applied = camera.isEnabled, onToggle = onToggle)
            }
        }
        WashiTape(tape, Modifier.align(Alignment.TopCenter).graphicsLayer { rotationZ = -tilt * 3f })
    }
}

@Composable
private fun TypeChip(workflow: CameraWorkflow?, modifier: Modifier = Modifier) {
    val label = when (workflow?.mode) {
        CameraWorkflowMode.AI_CREATIVE -> if (workflow.sprite != null) R.string.camera_type_ai_gif else R.string.camera_type_ai
        CameraWorkflowMode.LOCAL_STICKER -> R.string.camera_type_sticker
        null -> R.string.camera_type_classic
    }
    Text(
        stringResource(label),
        style = LumaType.Tiny.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp),
        color = Color.White,
        modifier = modifier.background(Color.Black.copy(alpha = 0.42f), LumaShapes.Pill).padding(horizontal = 7.dp, vertical = 3.dp),
    )
}

/** Museum-style catalogue number: where this camera sits on the dial. */
@Composable
private fun DialNumber(position: Int, modifier: Modifier = Modifier) {
    val palette = LocalLumaPalette.current
    Text(
        "№ $position",
        style = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 11.sp),
        color = palette.accent,
        modifier = modifier.background(Color.White.copy(alpha = 0.92f), LumaShapes.Pill).padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

@Composable
private fun DialToggle(applied: Boolean, onToggle: () -> Unit) {
    val palette = LocalLumaPalette.current
    val label = stringResource(if (applied) R.string.camera_manage_remove else R.string.camera_manage_add)
    val pop by animateFloatAsState(
        if (applied) 1f else 0.9f,
        spring(dampingRatio = Spring.DampingRatioHighBouncy, stiffness = Spring.StiffnessMedium),
        label = "dialToggle",
    )
    Box(
        Modifier.size(30.dp)
            .graphicsLayer { scaleX = pop; scaleY = pop }
            .clip(LumaShapes.Circle)
            .then(
                if (applied) Modifier.background(palette.accent)
                else Modifier.border(1.5.dp, palette.accent.copy(alpha = 0.5f), LumaShapes.Circle),
            )
            .clickable(role = Role.Switch, onClick = onToggle)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        LumaIconGlyph(if (applied) LumaIcon.Check else LumaIcon.Plus, if (applied) Color.White else palette.accent, size = 14.dp)
    }
}

/** A strip of masking tape with torn, zig-zag ends. */
@Composable
private fun WashiTape(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.width(56.dp).height(18.dp)) {
        val teeth = 4
        val tooth = size.height / teeth
        val bite = size.width * 0.04f
        val path = Path().apply {
            moveTo(0f, 0f)
            lineTo(size.width, 0f)
            for (i in 1..teeth) lineTo(size.width - if (i % 2 == 1) bite else 0f, tooth * i)
            lineTo(0f, size.height)
            for (i in teeth - 1 downTo 0) lineTo(if (i % 2 == 1) bite else 0f, tooth * i)
            close()
        }
        drawPath(path, color)
        drawLine(Color.White.copy(alpha = 0.35f), Offset(0f, size.height * 0.3f), Offset(size.width, size.height * 0.3f), strokeWidth = 1.dp.toPx())
    }
}

/** A scalloped wax seal stamped over sealed cameras. */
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

/**
 * Stand-in for a rewarded ad: the sealed print slowly regains its colour while the "ad" plays, the seal
 * fades away, then the pack downloads ("develops") and the camera unlocks.
 */
@Composable
private fun UnlockDialog(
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
                Text(stringResource(R.string.camera_unlock_watch), style = LumaType.Button, color = Color.White)
            }
            Text(
                stringResource(R.string.camera_unlock_later),
                style = LumaType.Caption,
                color = palette.mute.copy(alpha = if (isDownloading) 0.4f else 1f),
                modifier = Modifier.padding(top = 6.dp).clip(LumaShapes.Pill)
                    .clickable(enabled = !isDownloading, role = Role.Button, onClick = onDismiss)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}
