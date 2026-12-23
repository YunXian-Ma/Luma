package com.luma.feature.camera

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ZoomState
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Recording
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.luma.core.data.di.LumaGraph
import com.luma.core.designsystem.DarkCameraSurface
import com.luma.core.designsystem.GenieBox
import com.luma.core.designsystem.GenieOverlay
import com.luma.core.designsystem.LocalLumaToast
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.rememberGenieState
import com.luma.core.model.camera.CameraKind
import com.luma.core.model.camera.CameraProfile
import com.luma.core.model.camera.CapturePreferences
import com.luma.core.model.camera.EffectConfig
import com.luma.core.model.camera.PhotoFraming
import com.luma.core.model.photoset.CaptureResult
import com.luma.core.model.work.WorkStatus
import com.luma.core.sensor.rememberAmbientLux
import com.luma.core.sensor.rememberDeviceRotation
import com.luma.core.sensor.rememberLevelCorrection
import com.luma.core.sensor.rememberUprightRotation
import com.luma.core.ui.camera.ArcCameraSelector
import com.luma.core.ui.camera.ArcCenterY
import com.luma.core.ui.camera.CameraLabel
import com.luma.core.ui.localizedDescription
import com.luma.core.ui.localizedName
import com.luma.core.workflow.CameraWorkflowMode
import com.luma.core.workflow.parseWorkflow
import com.luma.core.workflow.previewPlan
import com.luma.feature.camera.capture.CameraPermissionPrompt
import com.luma.feature.camera.capture.CaptureTopBar
import com.luma.feature.camera.capture.CountdownOverlay
import com.luma.feature.camera.capture.RemoteAiConsentDialog
import com.luma.feature.camera.capture.ViewfinderPreview
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 相机页悬浮元素相对于状态栏底部的垂直偏移量（源自交互原型规范）。 */
private val TopBarTop = 10.dp
private val RecBadgeTop = 102.dp
private val CamLabelTop = 158.dp

/** GIF 相机单次点击录制的静音片段总时长（毫秒）。 */
private const val GIF_CLIP_MS = 2000L

/** 每 200ms 采集一帧（约 10 帧/段）：动作略显复古顿挫，但编码耗时约为 10fps 的一半。 */
private const val GIF_FRAME_MS = 200L
private const val GIF_MAX_SIDE = 640

/** 前置屏幕补光灯的照度迟滞阈值：低于 DARK_LUX 开启，高于 BRIGHT_LUX 关闭。 */
private const val DARK_LUX = 10f
private const val BRIGHT_LUX = 25f
private const val ZOOM_BAR_HIDE_MS = 1500L

/** 远程 AI 相机拍摄前的门控检查结果。 */
internal enum class RemoteAiCaptureGate { ALLOW, CONSENT_REQUIRED, UNAVAILABLE }

/** 判断当前相机在发起远程 AI 拍摄前是否已满足模型配置与用户授权条件。 */
internal fun remoteAiCaptureGate(
    usesRemoteAi: Boolean,
    imageModelAvailable: Boolean,
    consentEnabled: Boolean,
): RemoteAiCaptureGate = when {
    !usesRemoteAi -> RemoteAiCaptureGate.ALLOW
    !imageModelAvailable -> RemoteAiCaptureGate.UNAVAILABLE
    !consentEnabled -> RemoteAiCaptureGate.CONSENT_REQUIRED
    else -> RemoteAiCaptureGate.ALLOW
}

/**
 * 相机主页面。界面整体保持竖屏布局，而图标、标签与提示随手机姿态自动旋转保持正向。
 * 快门交互：单击拍照（或拍摄 GIF 片段）、双击翻转前后镜头、长按录制视频。
 */
@Composable
fun CameraScreen(
    graph: LumaGraph,
    onOpenGallery: () -> Unit,
    preferences: CapturePreferences,
    onUpdatePreferences: ((CapturePreferences) -> CapturePreferences) -> Unit,
) {
    val vm: CameraViewModel = viewModel(factory = CameraViewModel.Factory(graph))
    val ctx = LocalContext.current
    val resources = LocalResources.current
    val toast = LocalLumaToast.current
    val scope = rememberCoroutineScope()
    val cameras by vm.cameras.collectAsState()
    val selected by vm.selected.collectAsState()
    val badge by vm.badge.collectAsState()
    val remoteAiConsent by graph.remoteAiConsent.collectAsState()
    val imageModelProfiles by graph.imageModelProfiles.collectAsState()
    var showRemoteAiConsent by remember { mutableStateOf(false) }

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
    val gifSampler = remember { GifFrameSampler(GIF_MAX_SIDE, GIF_FRAME_MS) }
    val controller = remember {
        LifecycleCameraController(ctx).apply {
            setEnabledUseCases(CameraController.IMAGE_CAPTURE or CameraController.VIDEO_CAPTURE)
            setImageAnalysisResolutionSelector(
                ResolutionSelector.Builder()
                    .setResolutionStrategy(ResolutionStrategy(Size(GIF_MAX_SIDE, GIF_MAX_SIDE * 9 / 16), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                    .build(),
            )
            setImageAnalysisAnalyzer(Executors.newSingleThreadExecutor(), gifSampler)
        }
    }
    LaunchedEffect(granted, lifecycleOwner) {
        if (granted) controller.bindToLifecycle(lifecycleOwner)
    }

    val camera = cameras.getOrNull(selected)
    // GIF 相机将静态拍照替换为图像分析用例；多数设备硬件不支持同时开启拍照、录像与图像分析
    val gifMode = camera?.kind == CameraKind.GIF
    LaunchedEffect(gifMode) {
        controller.setEnabledUseCases(
            (if (gifMode) CameraController.IMAGE_ANALYSIS else CameraController.IMAGE_CAPTURE) or CameraController.VIDEO_CAPTURE,
        )
    }
    val deviceRotation by rememberDeviceRotation()
    val upright = rememberUprightRotation()
    val landscape = deviceRotation == 90 || deviceRotation == 270

    var frontCamera by remember { mutableStateOf(false) }
    var recordingMs by remember { mutableLongStateOf(-1L) }
    var recording by remember { mutableStateOf<Recording?>(null) }
    var focusIndex by remember { mutableIntStateOf(0) }
    var dragging by remember { mutableStateOf(false) }
    var labelVisible by remember { mutableStateOf(true) }
    val genie = rememberGenieState()
    var screenSize by remember { mutableStateOf(IntSize.Zero) }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    val isRecording = recordingMs >= 0
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var countdown by remember { mutableIntStateOf(0) }
    var countdownJob by remember { mutableStateOf<Job?>(null) }

    fun cancelCountdown() {
        countdownJob?.cancel()
        countdownJob = null
        countdown = 0
    }

    DisposableEffect(controller, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) cancelCountdown()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            cancelCountdown()
            recording?.stop()
            controller.unbind()
        }
    }

    // 变焦范围与当前倍率跟随 CameraX 上报的镜头能力；双指缩放时短暂显示变焦条
    var zoom by remember { mutableFloatStateOf(1f) }
    var minZoom by remember { mutableFloatStateOf(1f) }
    var maxZoom by remember { mutableFloatStateOf(1f) }
    var zoomTouchedAt by remember { mutableLongStateOf(0L) }
    var zoomBarVisible by remember { mutableStateOf(false) }
    DisposableEffect(controller, lifecycleOwner) {
        val observer = Observer<ZoomState> { state ->
            minZoom = state.minZoomRatio
            maxZoom = state.maxZoomRatio
            zoom = state.zoomRatio
        }
        controller.zoomState.observe(lifecycleOwner, observer)
        onDispose { controller.zoomState.removeObserver(observer) }
    }
    LaunchedEffect(zoomTouchedAt) {
        if (zoomTouchedAt == 0L) return@LaunchedEffect
        zoomBarVisible = true
        delay(ZOOM_BAR_HIDE_MS)
        zoomBarVisible = false
    }

    // 闪光灯全自动控制：后置镜头使用硬件自动闪光，前置镜头在暗光环境下启用屏幕补光
    val lux = rememberAmbientLux()
    var dark by remember { mutableStateOf(false) }
    LaunchedEffect(lux) {
        lux?.let { dark = if (dark) it < BRIGHT_LUX else it < DARK_LUX }
    }
    LaunchedEffect(frontCamera, dark) {
        val mode = when {
            !frontCamera -> ImageCapture.FLASH_MODE_AUTO
            dark -> ImageCapture.FLASH_MODE_SCREEN
            else -> ImageCapture.FLASH_MODE_OFF
        }
        runCatching { controller.imageCaptureFlashMode = mode }
            .onFailure { controller.imageCaptureFlashMode = ImageCapture.FLASH_MODE_OFF }
    }
    LaunchedEffect(frontCamera) {
        controller.cameraSelector = if (frontCamera) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
    }

    // 相机名称标签在拖动转盘时实时跟随显示，松手稳定 1.4 秒后自动淡出
    LaunchedEffect(selected, cameras.size, dragging) {
        labelVisible = true
        if (!dragging) {
            delay(1400)
            labelVisible = false
        }
    }
    // 录像或 GIF 采集期间每 250ms 累加计时器
    LaunchedEffect(isRecording) {
        while (recordingMs >= 0) {
            delay(250)
            if (recordingMs >= 0) recordingMs += 250
        }
    }

    val mainExecutor: Executor = ContextCompat.getMainExecutor(ctx)

    /** 将当前取景预览帧以 Genie 变形动画吸入相册图标（无可用预览帧时仅播放弹跳）。 */
    fun playGenie() {
        val shot = previewView?.bitmap
        scope.launch {
            if (shot != null) genie.play(shot, GenieBox(0f, 0f, screenSize.width.toFloat(), screenSize.height.toFloat()))
            else genie.bounce()
        }
    }

    // 后台作品生成完成后由相册角标自动提示；若生成失败则弹出轻提示告知用户
    var pendingWork by remember { mutableStateOf<Pair<Long, String>?>(null) }
    LaunchedEffect(pendingWork) {
        val (id, name) = pendingWork ?: return@LaunchedEffect
        if (vm.awaitFinished(id) == WorkStatus.FAILED) toast.show(resources.getString(R.string.camera_generate_failed, name))
        pendingWork = null
    }

    fun onCaptured(result: CaptureResult?, cam: CameraProfile) {
        val workId = result?.workId
        when {
            result == null -> toast.show(resources.getString(R.string.camera_save_failed))
            workId != null -> pendingWork = workId to cam.localizedName(ctx)
        }
    }

    // 触发 CameraX 静态拍照并保存至临时文件，随后交由 ViewModel 落库与后处理
    fun takePhoto() {
        val cam = camera ?: return
        val temp = vm.newTempFile("jpg")
        try {
            controller.takePicture(
                ImageCapture.OutputFileOptions.Builder(temp).build(),
                mainExecutor,
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                        playGenie()
                        vm.onPhoto(temp, cam) { r -> onCaptured(r, cam) }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        toast.show(resources.getString(R.string.camera_capture_failed))
                    }
                },
            )
        } catch (e: IllegalStateException) {
            Log.w("LumaCamera", "Camera was not ready for a photo", e)
            toast.show(resources.getString(R.string.camera_capture_failed))
        }
    }

    /** 长按快门录制常规有声视频；[gifClip] 为 true 时录制固定时长的静音片段用于合成 GIF。 */
    fun startRecording(gifClip: Boolean = false) {
        val cam = camera ?: return
        if (recording != null) return
        if (!granted) {
            toast.show(resources.getString(R.string.camera_permission_needed))
            return
        }
        val temp = vm.newTempFile("mp4")
        val audioConfig = if (!gifClip &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        ) androidx.camera.view.video.AudioConfig.create(true) else androidx.camera.view.video.AudioConfig.AUDIO_DISABLED
        recordingMs = 0
        if (gifClip) gifSampler.start()
        val active = controller.startRecording(
            FileOutputOptions.Builder(temp).build(),
            audioConfig,
            mainExecutor,
        ) { event ->
            if (event is VideoRecordEvent.Finalize) {
                recording = null
                recordingMs = -1
                val clip = if (gifClip) gifSampler.stop() else null
                when {
                    event.hasError() -> {
                        clip?.frames?.forEach { it.recycle() }
                        toast.show(resources.getString(if (gifClip) R.string.camera_gif_failed else R.string.camera_record_failed))
                    }
                    clip != null -> { playGenie(); vm.onGifClip(temp, cam, clip.frames, clip.delaysMs) { r -> onCaptured(r, cam) } }
                    else -> { playGenie(); vm.onVideo(temp) { r -> if (r == null) toast.show(resources.getString(R.string.camera_save_failed)) } }
                }
            }
        }
        recording = active
        if (gifClip) {
            scope.launch {
                delay(GIF_CLIP_MS)
                if (recording === active) active.stop()
            }
        }
    }

    fun captureSelected() {
        if (camera?.kind == CameraKind.GIF) startRecording(gifClip = true) else takePhoto()
    }

    fun onShutterTap() {
        val aiCaptureGate = remoteAiCaptureGate(
            usesRemoteAi = camera?.let { parseWorkflow(it.configJson)?.mode } == CameraWorkflowMode.AI_CREATIVE,
            imageModelAvailable = imageModelProfiles.active?.isConfigured == true,
            consentEnabled = remoteAiConsent,
        )
        when {
            recording != null -> recording?.stop()
            countdown > 0 -> cancelCountdown()
            !granted -> toast.show(resources.getString(R.string.camera_permission_needed))
            aiCaptureGate == RemoteAiCaptureGate.UNAVAILABLE -> toast.show(resources.getString(R.string.camera_ai_unavailable))
            aiCaptureGate == RemoteAiCaptureGate.CONSENT_REQUIRED -> showRemoteAiConsent = true
            camera != null && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) -> {
                val seconds = preferences.timer.seconds
                if (seconds == 0) captureSelected() else {
                    countdownJob = scope.launch {
                        for (remaining in seconds downTo 1) {
                            countdown = remaining
                            delay(1000)
                        }
                        countdown = 0
                        countdownJob = null
                        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                            captureSelected()
                        }
                    }
                }
            }
        }
    }

    fun flipLens() {
        if (recording != null) return
        frontCamera = !frontCamera
        toast.show(resources.getString(if (frontCamera) R.string.camera_front else R.string.camera_back))
    }

    DarkCameraSurface(black = true) {
        BoxWithConstraints(Modifier.fillMaxSize().onSizeChanged { screenSize = it }) {
            val screenH = maxHeight
            val dialHeight = screenH * 0.12f + ArcCenterY
            val frame = preferences.framing.fit(maxWidth.value, maxHeight.value)
            val frameModifier = Modifier.align(Alignment.Center).size(frame.width.dp, frame.height.dp)

            if (granted) {
                val plan = remember(camera) { camera?.takeUnless { it.kind == CameraKind.EFFECT }?.previewPlan() }
                val config = remember(camera) {
                    if (camera?.kind == CameraKind.EFFECT) EffectConfig.parse(camera.configJson) else plan?.grade
                }
                val overlays = plan?.overlays.orEmpty()
                ViewfinderPreview(
                    controller = controller,
                    effectConfig = config,
                    onPreviewViewCreated = { previewView = it },
                    onPinchZoom = { zoomChange ->
                        val next = (zoom * zoomChange).coerceIn(minZoom, maxZoom.coerceAtLeast(minZoom))
                        zoom = next
                        controller.setZoomRatio(next)
                        zoomTouchedAt = System.nanoTime()
                    },
                    modifier = frameModifier,
                )
                if (preferences.grid) {
                    GridOverlay(frameModifier, inset = preferences.framing == PhotoFraming.FULL)
                }
                WorkflowOverlays(overlays, graph.assets::file, frameModifier)
            } else {
                CameraPermissionPrompt(
                    uprightRotation = upright,
                    onRequestPermission = { permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)) },
                )
            }

            // 全屏渐变暗角遮罩：顶部与底部压暗以突出控件，中间取景区域保持通透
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

            if (preferences.level && granted) {
                rememberLevelCorrection()?.let { LevelOverlay(it, upright, Modifier.align(Alignment.Center)) }
            }

            CaptureTopBar(
                topOffset = TopBarTop,
                uprightRotation = upright,
                badge = badge,
                genie = genie,
                onOpenGallery = onOpenGallery,
                onOpenSettings = {
                    if (isRecording) {
                        toast.show(resources.getString(R.string.camera_settings_stop_recording))
                    } else {
                        cancelCountdown()
                        settingsOpen = true
                    }
                },
            )

            if (isRecording) {
                RecordingBadge(
                    recordingMs, upright,
                    Modifier.align(if (landscape) Alignment.Center else Alignment.TopCenter)
                        .then(if (landscape) Modifier else Modifier.statusBarsPadding().padding(top = RecBadgeTop)),
                )
            }

            // 相机名称与描述提示：竖屏时位于顶栏下方，横屏时居中显示在取景器上方
            val labelAlpha by animateFloatAsState(if (labelVisible && !isRecording) 1f else 0f, tween(500), label = "camLabel")
            val labelCamera = cameras.getOrNull(if (dragging) focusIndex else selected)
            if (labelCamera != null) {
                CameraLabel(
                    name = labelCamera.localizedName(),
                    description = labelCamera.localizedDescription(),
                    rotation = upright,
                    modifier = Modifier
                        .align(if (landscape) Alignment.Center else Alignment.TopCenter)
                        .then(if (landscape) Modifier else Modifier.statusBarsPadding().padding(top = CamLabelTop))
                        .alpha(labelAlpha),
                )
            }

            AnimatedVisibility(
                visible = zoomBarVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = dialHeight + 18.dp),
            ) {
                ZoomBar(zoom, minZoom, maxZoom.coerceAtLeast(minZoom + 0.01f), upright)
            }

            ArcCameraSelector(
                cameras = cameras,
                selectedIndex = selected,
                recording = isRecording,
                onSelect = { index ->
                    if (index != selected) cancelCountdown()
                    vm.select(index)
                },
                onFocusChange = { index, isDragging ->
                    focusIndex = index
                    dragging = isDragging
                },
                onShutterTap = { onShutterTap() },
                onShutterDoubleTap = { cancelCountdown(); flipLens() },
                onShutterLongPress = { cancelCountdown(); startRecording() },
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(dialHeight),
                iconRotation = upright,
            )

            if (countdown > 0) {
                CountdownOverlay(
                    countdown = countdown,
                    uprightRotation = upright,
                    onCancel = ::cancelCountdown,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            GenieOverlay(genie)
        }

        if (settingsOpen) {
            CameraSettingsDialog(preferences, onUpdatePreferences) { settingsOpen = false }
        }
        if (showRemoteAiConsent) {
            RemoteAiConsentDialog(
                onAccept = {
                    scope.launch {
                        if (graph.updateRemoteAiConsent(true)) showRemoteAiConsent = false
                        else toast.show(resources.getString(R.string.camera_remote_consent_unavailable))
                    }
                },
                onDismiss = { showRemoteAiConsent = false },
            )
        }
    }
}
