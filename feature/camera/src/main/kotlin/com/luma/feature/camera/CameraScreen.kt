package com.luma.feature.camera

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.view.View
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Recording
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.luma.core.common.formatDuration
import com.luma.core.data.di.LumaGraph
import com.luma.core.designsystem.DarkCameraSurface
import com.luma.core.designsystem.LocalLumaToast
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconButton
import com.luma.core.designsystem.LumaIconGlyph
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.image.EffectRenderer
import com.luma.core.model.camera.BuiltInCameraKey
import com.luma.core.model.camera.CameraKind
import com.luma.core.model.camera.CameraProfile
import com.luma.core.model.camera.EffectConfig
import com.luma.core.model.work.WorkStatus
import java.util.concurrent.Executor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Prototype offsets (dp below the status bar) for the floating camera-page elements. */
private val TopBarTop = 10.dp
private val SheetTop = 57.dp
private val RecBadgeTop = 102.dp
private val CamLabelTop = 158.dp

/** Length of the silent clip the GIF camera records per tap before turning it into a GIF. */
private const val GIF_CLIP_MS = 2500L
private const val GIF_FRAME_MS = 100L
private const val GIF_MAX_SIDE = 480

private fun Bitmap.scaledToMaxSide(maxSide: Int): Bitmap {
    val scale = maxSide.toFloat() / maxOf(width, height)
    if (scale >= 1f) return this
    val scaled = Bitmap.createScaledBitmap(this, (width * scale).toInt().coerceAtLeast(1), (height * scale).toInt().coerceAtLeast(1), true)
    if (scaled !== this) recycle()
    return scaled
}

/** Cameras whose result is produced by a background work instead of being ready immediately. */
private fun CameraProfile.producesBackgroundWork(): Boolean =
    kind == CameraKind.SPLIT || kind == CameraKind.GIF || key == BuiltInCameraKey.CUTOUT

/**
 * Home screen. [onWorkReady] is called with a finished work id after a photo or video;
 * [onCreateCamera] opens the custom-camera flow owned by the gallery feature.
 */
@Composable
fun CameraScreen(
    graph: LumaGraph,
    onOpenGallery: () -> Unit,
    onWorkReady: (Long) -> Unit,
    onCreateCamera: () -> Unit,
) {
    val vm: CameraViewModel = viewModel(factory = CameraViewModel.Factory(graph))
    val ctx = LocalContext.current
    val toast = LocalLumaToast.current
    val scope = rememberCoroutineScope()
    val cameras by vm.cameras.collectAsState()
    val selected by vm.selected.collectAsState()
    val badge by vm.badge.collectAsState()

    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        granted = r[Manifest.permission.CAMERA] == true
    }
    LaunchedEffect(Unit) {
        if (!granted) permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val controller = remember {
        LifecycleCameraController(ctx).apply {
            setEnabledUseCases(CameraController.IMAGE_CAPTURE or CameraController.VIDEO_CAPTURE)
        }
    }
    LaunchedEffect(granted) {
        if (granted) controller.bindToLifecycle(lifecycleOwner)
    }

    val camera = cameras.getOrNull(selected)
    var zoom by remember { mutableFloatStateOf(1f) }
    var flashOn by remember { mutableStateOf(false) }
    var frontCamera by remember { mutableStateOf(false) }
    var showSheet by remember { mutableStateOf(false) }
    var recordingMs by remember { mutableLongStateOf(-1L) }
    var recording by remember { mutableStateOf<Recording?>(null) }
    var focusIndex by remember { mutableIntStateOf(0) }
    var dragging by remember { mutableStateOf(false) }
    var labelVisible by remember { mutableStateOf(true) }
    val flash = remember { Animatable(0f) }
    val fly = remember { Animatable(0f) }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    val isRecording = recordingMs >= 0

    // The label follows the dial while dragging, then fades 1.4s after the dial settles.
    LaunchedEffect(selected, cameras.size, dragging) {
        labelVisible = true
        if (!dragging) {
            delay(1400)
            labelVisible = false
        }
    }
    LaunchedEffect(zoom) { controller.setZoomRatio(zoom.coerceIn(1f, 3f)) }
    LaunchedEffect(flashOn) {
        controller.imageCaptureFlashMode = if (flashOn) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
    }
    LaunchedEffect(frontCamera) {
        controller.cameraSelector = if (frontCamera) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
    }
    LaunchedEffect(isRecording) {
        while (recordingMs >= 0) {
            delay(250)
            if (recordingMs >= 0) recordingMs += 250
        }
    }

    val mainExecutor: Executor = ContextCompat.getMainExecutor(ctx)

    // Nine-grid, cutout and GIF works finish in the background; open the reveal once ready.
    var pendingWork by remember { mutableStateOf<Pair<Long, String>?>(null) }
    LaunchedEffect(pendingWork) {
        val (id, name) = pendingWork ?: return@LaunchedEffect
        when (vm.awaitFinished(id)) {
            WorkStatus.COMPLETED -> onWorkReady(id)
            WorkStatus.FAILED -> toast.show("「$name」生成失败，可在图库重试")
            else -> Unit
        }
        pendingWork = null
    }

    fun onCaptured(id: Long?, cam: CameraProfile) {
        when {
            id == null -> toast.show("保存失败，请重试")
            cam.producesBackgroundWork() -> {
                toast.show("原图已保存，正在生成「${cam.name}」")
                pendingWork = id to cam.name
            }
            else -> scope.launch {
                fly.snapTo(0f)
                fly.animateTo(1f, tween(520))
                fly.snapTo(0f)
                onWorkReady(id)
            }
        }
    }

    fun takePhoto() {
        val cam = camera ?: return
        val temp = vm.newTempFile("jpg")
        if (flashOn) {
            scope.launch {
                flash.snapTo(0.85f)
                flash.animateTo(0f, tween(320))
            }
        }
        controller.takePicture(
            ImageCapture.OutputFileOptions.Builder(temp).build(),
            mainExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    vm.onPhoto(temp, cam) { id -> onCaptured(id, cam) }
                }

                override fun onError(exception: ImageCaptureException) {
                    toast.show("拍摄失败：${exception.message ?: "未知错误"}")
                }
            },
        )
    }

    /** Long press records a normal video; [gifClip] records a short silent clip for the GIF camera. */
    fun startRecording(gifClip: Boolean = false) {
        val cam = camera ?: return
        if (recording != null) return
        val temp = vm.newTempFile("mp4")
        val hasAudio = !gifClip &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val frames = mutableListOf<Bitmap>()
        recordingMs = 0
        val active = controller.startRecording(
            FileOutputOptions.Builder(temp).build(),
            androidx.camera.view.video.AudioConfig.create(hasAudio),
            mainExecutor,
        ) { event ->
            if (event is VideoRecordEvent.Finalize) {
                recording = null
                recordingMs = -1
                when {
                    event.hasError() -> {
                        frames.forEach { it.recycle() }
                        toast.show(if (gifClip) "GIF 拍摄失败，请重试" else "录制失败")
                    }
                    gifClip -> vm.onGifClip(temp, cam, frames.toList(), GIF_FRAME_MS.toInt()) { id -> onCaptured(id, cam) }
                    else -> vm.onVideo(temp, cam) { id -> if (id != null) onWorkReady(id) else toast.show("保存失败，请重试") }
                }
            }
        }
        recording = active
        if (gifClip) {
            // Sample the live preview while the clip records so the GIF needs no video decoding.
            scope.launch {
                val end = System.currentTimeMillis() + GIF_CLIP_MS
                while (System.currentTimeMillis() < end && recording === active) {
                    previewView?.bitmap?.let { raw ->
                        frames += raw.scaledToMaxSide(GIF_MAX_SIDE)
                    }
                    delay(GIF_FRAME_MS)
                }
                active.stop()
            }
        }
    }

    fun onShutterTap() {
        when {
            recording != null -> recording?.stop()
            camera?.kind == CameraKind.GIF -> startRecording(gifClip = true)
            else -> takePhoto()
        }
    }

    DarkCameraSurface(black = true) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val screenH = maxHeight

            if (granted) {
                val config = remember(camera) { camera?.takeIf { it.kind == CameraKind.EFFECT }?.let { EffectConfig.parse(it.configJson) } }
                AndroidView(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, _, z, _ -> zoom = (zoom * z).coerceIn(1f, 3f) }
                        },
                    factory = { c ->
                        PreviewView(c).apply {
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            this.controller = controller
                            previewView = this
                        }
                    },
                    update = { view ->
                        // The same colour matrix used for saved photos, applied to the live preview.
                        val paint = config?.let {
                            Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix(EffectRenderer.colorMatrix(it))) }
                        }
                        view.setLayerType(if (paint != null) View.LAYER_TYPE_HARDWARE else View.LAYER_TYPE_NONE, paint)
                    },
                )
            } else {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("需要相机权限才能拍摄", style = LumaType.Body, color = Color.White)
                    Box(
                        Modifier.padding(top = 14.dp).clip(LumaShapes.Pill).background(LumaColors.AccentBlue)
                            .clickable { permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)) }
                            .padding(horizontal = 22.dp, vertical = 11.dp),
                    ) { Text("授权相机", style = LumaType.Button, color = Color.White) }
                }
            }

            // Rule-of-thirds grid is always on, inside the 14%..84% band (prototype #grid).
            GridOverlay(Modifier.fillMaxSize())

            // One full-screen scrim: darker at the top and bottom, clear through the middle.
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to LumaColors.ScrimStrong,
                        0.3f to Color.Transparent,
                        0.6f to Color.Transparent,
                        1f to LumaColors.ScrimBottom,
                    ),
                ),
            )

            // Top bar: gallery · settings
            Row(
                Modifier.statusBarsPadding().padding(top = TopBarTop).fillMaxWidth().height(40.dp).padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box {
                    LumaIconButton(LumaIcon.Photo, "图库", {
                        showSheet = false
                        onOpenGallery()
                    })
                    if (badge.processing > 0 || badge.unseen > 0) {
                        GalleryBadge(busy = badge.processing > 0, modifier = Modifier.align(Alignment.TopEnd).offset(4.dp, (-2).dp))
                    }
                }
                LumaIconButton(LumaIcon.More, "相机设置", { showSheet = !showSheet })
            }

            if (isRecording) {
                Row(
                    Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = RecBadgeTop)
                        .clip(LumaShapes.Pill).background(Color.Black.copy(alpha = 0.5f))
                        .padding(horizontal = 11.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    val blink by rememberInfiniteTransition(label = "recDot")
                        .animateFloat(1f, 0.35f, infiniteRepeatable(tween(1000), RepeatMode.Reverse), label = "recDotAlpha")
                    Box(Modifier.size(8.dp).alpha(blink).background(LumaColors.RecordRed, LumaShapes.Circle))
                    Text(formatDuration(recordingMs), style = LumaType.Caption.copy(fontSize = 13.sp, fontFeatureSettings = "tnum"), color = Color.White)
                }
            }

            // Camera name / description, fades with the dial
            val labelAlpha by animateFloatAsState(if (labelVisible && !isRecording) 1f else 0f, tween(500), label = "camLabel")
            cameras.getOrNull(if (dragging) focusIndex else selected)?.let { cam ->
                Column(
                    Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = CamLabelTop).alpha(labelAlpha),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(cam.name, style = LumaType.CamName, color = Color.White)
                    cam.description?.let {
                        Text(
                            it, style = LumaType.Body, color = Color.White.copy(alpha = 0.85f),
                            textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 280.dp),
                        )
                    }
                }
            }

            // The dial's centre item is the shutter: tap = photo (or stop), hold = record.
            ArcCameraSelector(
                cameras = cameras,
                selectedIndex = selected,
                recording = isRecording,
                onSelect = vm::select,
                onFocusChange = { index, isDragging ->
                    focusIndex = index
                    dragging = isDragging
                },
                onShutterTap = { onShutterTap() },
                onShutterLongPress = { startRecording() },
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(screenH * 0.12f + ArcCenterY),
            )

            if (showSheet) {
                Box(
                    Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { showSheet = false },
                )
                QuickSheet(
                    flashOn = flashOn,
                    modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = SheetTop, end = 14.dp),
                    onFlip = {
                        frontCamera = !frontCamera
                        toast.show(if (frontCamera) "已切换前置镜头" else "已切换后置镜头")
                    },
                    onFlash = {
                        flashOn = !flashOn
                        toast.show(if (flashOn) "闪光灯已开启" else "闪光灯已关闭")
                    },
                    onZoomOut = { zoom = (zoom - 0.5f).coerceAtLeast(1f) },
                    onZoomIn = { zoom = (zoom + 0.5f).coerceAtMost(3f) },
                    onCustom = {
                        showSheet = false
                        onCreateCamera()
                    },
                )
            }

            // Shutter flash, then a thumbnail flying toward the gallery button
            if (flash.value > 0f) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = flash.value)))
            if (fly.value > 0f) {
                val t = fly.value
                Box(
                    Modifier
                        .offset { IntOffset(((1 - t) * 160.dp.toPx() + 16.dp.toPx()).toInt(), ((1 - t) * 420.dp.toPx() + 60.dp.toPx()).toInt()) }
                        .size(80.dp)
                        .scale(1f - 0.65f * t)
                        .alpha(1f - 0.4f * t)
                        .clip(LumaShapes.Tile)
                        .background(Color.White),
                )
            }
        }
    }
}

/** 9dp accent dot with a dark 2dp halo; pulses while a work is still processing. */
@Composable
private fun GalleryBadge(busy: Boolean, modifier: Modifier = Modifier) {
    val pulse by rememberInfiniteTransition(label = "galBadge")
        .animateFloat(1f, 0.4f, infiniteRepeatable(tween(1200), RepeatMode.Reverse), label = "galBadgeAlpha")
    Box(
        modifier.size(13.dp).alpha(if (busy) pulse else 1f).background(Color.Black.copy(alpha = 0.35f), LumaShapes.Circle),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(9.dp).background(LumaColors.AccentBlue, LumaShapes.Circle))
    }
}

/** Prototype `.sheetbox`: flip · flash · zoom · custom camera in one translucent row. */
@Composable
private fun QuickSheet(
    flashOn: Boolean,
    onFlip: () -> Unit,
    onFlash: () -> Unit,
    onZoomOut: () -> Unit,
    onZoomIn: () -> Unit,
    onCustom: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier
            .clip(shape)
            .background(LumaColors.GlassDark)
            .border(1.dp, Color.White.copy(alpha = 0.15f), shape)
            .padding(5.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QuickButton(LumaIcon.Flip, "切换镜头", pressed = false, onClick = onFlip)
        QuickButton(LumaIcon.Flash, "闪光灯", pressed = flashOn, onClick = onFlash)
        Row(
            Modifier.height(42.dp).widthIn(min = 84.dp).padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ZoomStep("−", onZoomOut)
            Text("变焦", fontSize = 11.sp, color = Color.White.copy(alpha = 0.72f))
            ZoomStep("+", onZoomIn)
        }
        QuickButton(LumaIcon.Add, "自定义", pressed = false, onClick = onCustom)
    }
}

@Composable
private fun QuickButton(icon: LumaIcon, text: String, pressed: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(9.dp)
    Row(
        Modifier.height(42.dp).widthIn(min = 62.dp).clip(shape)
            .background(if (pressed) Color.White.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LumaIconGlyph(icon, Color.White.copy(alpha = if (pressed) 1f else 0.84f), size = 17.dp)
        Text(text, fontSize = 11.sp, color = Color.White.copy(alpha = if (pressed) 1f else 0.84f))
    }
}

@Composable
private fun ZoomStep(symbol: String, onClick: () -> Unit) {
    Box(
        Modifier.size(width = 25.dp, height = 28.dp).clip(RoundedCornerShape(7.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, fontSize = 18.sp, color = Color.White.copy(alpha = 0.78f))
    }
}

@Composable
private fun GridOverlay(modifier: Modifier) {
    Canvas(modifier) {
        val top = size.height * 0.14f
        val bottom = size.height * 0.84f
        val h = bottom - top
        val stroke = 1.dp.toPx()
        for (i in 1..2) {
            val x = size.width * i / 3f
            drawLine(LumaColors.GridLine, Offset(x, top), Offset(x, bottom), stroke)
            val y = top + h * i / 3f
            drawLine(LumaColors.GridLine, Offset(0f, y), Offset(size.width, y), stroke)
        }
    }
}
