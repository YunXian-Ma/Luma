package com.luma.feature.camera

import android.Manifest
import android.content.pm.PackageManager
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
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.luma.core.common.formatDuration
import com.luma.core.data.LumaGraph
import com.luma.core.designsystem.DarkCameraSurface
import com.luma.core.designsystem.LocalLumaToast
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconButton
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.designsystem.StatusDot
import com.luma.core.media.EffectRenderer
import com.luma.core.model.CameraKind
import com.luma.core.model.EffectConfig
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.Executor

private const val LONG_PRESS_MS = 450L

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
    var showGrid by remember { mutableStateOf(true) }
    var showSheet by remember { mutableStateOf(false) }
    var recordingMs by remember { mutableLongStateOf(-1L) }
    var recording by remember { mutableStateOf<Recording?>(null) }
    var labelVisible by remember { mutableStateOf(true) }
    val flash = remember { Animatable(0f) }
    val fly = remember { Animatable(0f) }

    LaunchedEffect(selected, cameras.size) {
        labelVisible = true
        delay(1400)
        labelVisible = false
    }
    LaunchedEffect(zoom) { controller.setZoomRatio(zoom.coerceIn(1f, 3f)) }
    LaunchedEffect(flashOn) {
        controller.imageCaptureFlashMode = if (flashOn) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
    }
    LaunchedEffect(recordingMs >= 0) {
        while (recordingMs >= 0) {
            delay(250)
            if (recordingMs >= 0) recordingMs += 250
        }
    }

    val mainExecutor: Executor = ContextCompat.getMainExecutor(ctx)

    fun takePhoto() {
        val cam = camera ?: return
        val temp = vm.newTempFile("jpg")
        scope.launch {
            flash.snapTo(0.9f)
            flash.animateTo(0f, tween(320))
        }
        controller.takePicture(
            ImageCapture.OutputFileOptions.Builder(temp).build(),
            mainExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    vm.onPhoto(temp, cam) { id ->
                        if (id == null) {
                            toast.show("保存失败，请重试")
                        } else {
                            scope.launch {
                                fly.snapTo(0f)
                                fly.animateTo(1f, tween(520))
                                fly.snapTo(0f)
                                onWorkReady(id)
                            }
                        }
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    toast.show("拍摄失败：${exception.message ?: "未知错误"}")
                }
            },
        )
    }

    fun startRecording() {
        val cam = camera ?: return
        if (recording != null) return
        val temp = vm.newTempFile("mp4")
        val hasAudio = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        recordingMs = 0
        recording = controller.startRecording(
            FileOutputOptions.Builder(temp).build(),
            androidx.camera.video.AudioConfig.create(hasAudio),
            mainExecutor,
        ) { event ->
            if (event is VideoRecordEvent.Finalize) {
                recording = null
                recordingMs = -1
                if (event.hasError()) {
                    toast.show("录制失败")
                } else {
                    vm.onVideo(temp, cam) { id -> if (id != null) onWorkReady(id) else toast.show("保存失败，请重试") }
                }
            }
        }
    }

    fun stopRecording() {
        recording?.stop()
    }

    DarkCameraSurface(black = true) {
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

        if (showGrid) GridOverlay(Modifier.fillMaxSize())

        // Scrims keep the controls legible over bright previews.
        Box(Modifier.fillMaxWidth().height(140.dp).background(Brush.verticalGradient(listOf(LumaColors.ScrimStrong, Color.Transparent))))
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(320.dp).background(Brush.verticalGradient(listOf(Color.Transparent, LumaColors.ScrimBottom))))

        // Top bar
        Row(
            Modifier.statusBarsPadding().fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box {
                LumaIconButton(LumaIcon.Gallery, "图库", onOpenGallery)
                if (badge.processing > 0 || badge.unseen > 0) {
                    StatusDot(pulsing = badge.processing > 0, modifier = Modifier.align(Alignment.TopEnd))
                }
            }
            if (recordingMs >= 0) {
                Row(
                    Modifier.clip(LumaShapes.Pill).background(LumaColors.GlassDark).padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(8.dp).background(LumaColors.RecordRed, LumaShapes.Circle))
                    Text(" " + formatDuration(recordingMs), style = LumaType.Timer, color = Color.White)
                }
            }
            LumaIconButton(LumaIcon.More, "更多", { showSheet = !showSheet })
        }

        // Camera name / description label
        if (camera != null) {
            Column(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 270.dp).alpha(if (labelVisible) 1f else 0f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(camera.name, style = LumaType.CamName, color = Color.White)
                camera.description?.let { Text(it, style = LumaType.Caption, color = Color(0xCCFFFFFF)) }
            }
        }

        if (zoom > 1.01f) {
            Text(
                "%.1fx".format(zoom), style = LumaType.Tiny, color = Color.White,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 300.dp)
                    .clip(LumaShapes.Pill).background(LumaColors.GlassDark).padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }

        // Arc selector
        Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 24.dp)) {
            ArcCameraSelector(cameras = cameras, selectedIndex = selected, onSelect = vm::select)
        }

        // Shutter: tap = photo, long press (>450ms) = record
        Box(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 190.dp).size(76.dp)
                .pointerInput(camera) {
                    detectTapGestures(
                        onTap = { if (recording == null) takePhoto() },
                        onPress = {
                            val job = scope.launch {
                                delay(LONG_PRESS_MS)
                                startRecording()
                            }
                            tryAwaitRelease()
                            job.cancel()
                            stopRecording()
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(if (recordingMs >= 0) 76.dp else 68.dp)
                    .border(if (recordingMs >= 0) 4.dp else 3.dp, if (recordingMs >= 0) LumaColors.RecordRed else Color.White, LumaShapes.Circle),
            )
            Box(
                Modifier.size(if (recordingMs >= 0) 30.dp else 54.dp).clip(if (recordingMs >= 0) LumaShapes.Tile else LumaShapes.Circle)
                    .background(if (recordingMs >= 0) LumaColors.RecordGlowRed else Color.White),
            )
        }

        if (showSheet) {
            Column(
                Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 64.dp, end = 16.dp)
                    .clip(LumaShapes.Sheet).background(LumaColors.ModalCard).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SheetRow(LumaIcon.Flip, "翻转镜头") {
                    controller.cameraSelector =
                        if (controller.cameraSelector == CameraSelector.DEFAULT_BACK_CAMERA) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                }
                SheetRow(if (flashOn) LumaIcon.Flash else LumaIcon.FlashOff, if (flashOn) "闪光灯：开" else "闪光灯：关") { flashOn = !flashOn }
                SheetRow(LumaIcon.Grid, if (showGrid) "隐藏网格" else "显示网格") { showGrid = !showGrid }
                SheetRow(LumaIcon.Plus, "放大") { zoom = (zoom + 0.5f).coerceAtMost(3f) }
                SheetRow(LumaIcon.Minus, "缩小") { zoom = (zoom - 0.5f).coerceAtLeast(1f) }
                SheetRow(LumaIcon.Add, "自定义相机") {
                    showSheet = false
                    onCreateCamera()
                }
            }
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

@Composable
private fun SheetRow(icon: LumaIcon, text: String, onClick: () -> Unit) {
    Row(Modifier.clickable(onClick = onClick).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        LumaIconButton(icon, text, onClick)
        Text("  $text", style = LumaType.Button, color = Color.White, modifier = Modifier.padding(end = 6.dp))
    }
}

@Composable
private fun GridOverlay(modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        for (i in 1..2) {
            drawLine(LumaColors.GridLine, Offset(size.width * i / 3, 0f), Offset(size.width * i / 3, size.height), 1.dp.toPx())
            drawLine(LumaColors.GridLine, Offset(0f, size.height * i / 3), Offset(size.width, size.height * i / 3), 1.dp.toPx())
        }
    }
}
