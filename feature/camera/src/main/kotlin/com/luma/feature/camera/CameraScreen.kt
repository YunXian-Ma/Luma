package com.luma.feature.camera

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.util.Log
import android.util.Size
import android.view.View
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Observer
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.luma.core.data.di.LumaGraph
import com.luma.core.designsystem.BusyBadge
import com.luma.core.designsystem.DarkCameraSurface
import com.luma.core.designsystem.GenieBox
import com.luma.core.designsystem.GenieOverlay
import com.luma.core.designsystem.LocalLumaToast
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconButton
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.designsystem.NewBadge
import com.luma.core.designsystem.rememberGenieState
import com.luma.core.image.EffectRenderer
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
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Prototype offsets (dp below the status bar) for the floating camera-page elements. */
private val TopBarTop = 10.dp
private val RecBadgeTop = 102.dp
private val CamLabelTop = 158.dp

/** Length of the silent clip the GIF camera records per tap before turning it into a GIF. */
private const val GIF_CLIP_MS = 2000L

/** One frame every 200 ms (about 10 per clip): rougher motion, but roughly half the encoding time of 10 fps. */
private const val GIF_FRAME_MS = 200L
private const val GIF_MAX_SIDE = 640

/** Front-camera screen flash kicks in below DARK_LUX and turns off again above BRIGHT_LUX. */
private const val DARK_LUX = 10f
private const val BRIGHT_LUX = 25f
private const val ZOOM_BAR_HIDE_MS = 1500L

internal enum class RemoteAiCaptureGate { ALLOW, CONSENT_REQUIRED, UNAVAILABLE }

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

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Home screen. The UI stays portrait while labels and icons turn with the phone. Shutter: tap to
 * shoot, double-tap to flip the lens, hold to record.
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
    val toast = LocalLumaToast.current
    val scope = rememberCoroutineScope()
    val cameras by vm.cameras.collectAsState()
    val selected by vm.selected.collectAsState()
    val badge by vm.badge.collectAsState()
    val remoteAiConsent by graph.remoteAiConsent.collectAsState()
    val imageModelSettings by graph.imageModelSettings.collectAsState()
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
    // The GIF camera swaps still capture for image analysis; devices can't run all of them at once.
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

    // Zoom follows the lens limits reported by CameraX; the bar shows while pinching.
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

    // Flash is automatic: the back lens uses its LED on auto, the front lens lights the screen in the dark.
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

    // The label follows the dial while dragging, then fades 1.4s after the dial settles.
    LaunchedEffect(selected, cameras.size, dragging) {
        labelVisible = true
        if (!dragging) {
            delay(1400)
            labelVisible = false
        }
    }
    LaunchedEffect(isRecording) {
        while (recordingMs >= 0) {
            delay(250)
            if (recordingMs >= 0) recordingMs += 250
        }
    }

    val mainExecutor: Executor = ContextCompat.getMainExecutor(ctx)

    /** Fly the current preview frame into the gallery icon (or just pop the icon). */
    fun playGenie() {
        val shot = previewView?.bitmap
        scope.launch {
            if (shot != null) genie.play(shot, GenieBox(0f, 0f, screenSize.width.toFloat(), screenSize.height.toFloat()))
            else genie.bounce()
        }
    }

    // Creations finish in the background; the gallery badge announces them, failures get a toast.
    var pendingWork by remember { mutableStateOf<Pair<Long, String>?>(null) }
    LaunchedEffect(pendingWork) {
        val (id, name) = pendingWork ?: return@LaunchedEffect
        if (vm.awaitFinished(id) == WorkStatus.FAILED) toast.show(ctx.getString(R.string.camera_generate_failed, name))
        pendingWork = null
    }

    fun onCaptured(result: CaptureResult?, cam: CameraProfile) {
        val workId = result?.workId
        when {
            result == null -> toast.show(ctx.getString(R.string.camera_save_failed))
            workId != null -> pendingWork = workId to cam.localizedName(ctx)
        }
    }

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
                        toast.show(ctx.getString(R.string.camera_capture_failed))
                    }
                },
            )
        } catch (e: IllegalStateException) {
            Log.w("LumaCamera", "Camera was not ready for a photo", e)
            toast.show(ctx.getString(R.string.camera_capture_failed))
        }
    }

    /** Long press records a normal video; [gifClip] records a short silent clip for the GIF camera. */
    fun startRecording(gifClip: Boolean = false) {
        val cam = camera ?: return
        if (recording != null) return
        if (!granted) {
            toast.show(ctx.getString(R.string.camera_permission_needed))
            return
        }
        val temp = vm.newTempFile("mp4")
        val hasAudio = !gifClip &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        recordingMs = 0
        if (gifClip) gifSampler.start()
        val active = controller.startRecording(
            FileOutputOptions.Builder(temp).build(),
            androidx.camera.view.video.AudioConfig.create(hasAudio),
            mainExecutor,
        ) { event ->
            if (event is VideoRecordEvent.Finalize) {
                recording = null
                recordingMs = -1
                val clip = if (gifClip) gifSampler.stop() else null
                when {
                    event.hasError() -> {
                        clip?.frames?.forEach { it.recycle() }
                        toast.show(ctx.getString(if (gifClip) R.string.camera_gif_failed else R.string.camera_record_failed))
                    }
                    clip != null -> { playGenie(); vm.onGifClip(temp, cam, clip.frames, clip.delaysMs) { r -> onCaptured(r, cam) } }
                    else -> { playGenie(); vm.onVideo(temp) { r -> if (r == null) toast.show(ctx.getString(R.string.camera_save_failed)) } }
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
            imageModelAvailable = imageModelSettings.isConfigured,
            consentEnabled = remoteAiConsent,
        )
        when {
            recording != null -> recording?.stop()
            countdown > 0 -> cancelCountdown()
            !granted -> toast.show(ctx.getString(R.string.camera_permission_needed))
            aiCaptureGate == RemoteAiCaptureGate.UNAVAILABLE -> toast.show(ctx.getString(R.string.camera_ai_unavailable))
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
        toast.show(ctx.getString(if (frontCamera) R.string.camera_front else R.string.camera_back))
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
                AndroidView(
                    modifier = frameModifier
                        .pointerInput(Unit) {
                            detectTransformGestures { _, _, z, _ ->
                                if (z != 1f) {
                                    val next = (zoom * z).coerceIn(minZoom, maxZoom.coerceAtLeast(minZoom))
                                    zoom = next
                                    controller.setZoomRatio(next)
                                    zoomTouchedAt = System.nanoTime()
                                }
                            }
                        },
                    factory = { c ->
                        PreviewView(c).apply {
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            this.controller = controller
                            c.findActivity()?.window?.let(::setScreenFlashWindow)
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
                if (preferences.grid) {
                    GridOverlay(frameModifier, inset = preferences.framing == PhotoFraming.FULL)
                }
                WorkflowOverlays(overlays, graph.assets::file, frameModifier)
            } else {
                Column(
                    Modifier.fillMaxSize().graphicsLayer { rotationZ = upright },
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(stringResource(R.string.camera_permission_needed), style = LumaType.Body, color = Color.White)
                    Box(
                        Modifier.padding(top = 14.dp).clip(LumaShapes.Pill).background(LumaColors.AccentBlue)
                            .clickable { permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)) }
                            .padding(horizontal = 22.dp, vertical = 11.dp),
                    ) { Text(stringResource(R.string.camera_permission_grant), style = LumaType.Button, color = Color.White) }
                }
            }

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

            if (preferences.level && granted) {
                rememberLevelCorrection()?.let { LevelOverlay(it, upright, Modifier.align(Alignment.Center)) }
            }

            Row(
                Modifier.statusBarsPadding().padding(top = TopBarTop).fillMaxWidth().height(40.dp).padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .graphicsLayer {
                            rotationZ = upright
                            scaleX = genie.targetScale
                            scaleY = genie.targetScale
                        }
                        .onGloballyPositioned { c -> c.boundsInRoot().let { b -> genie.target = GenieBox(b.left, b.top, b.width, b.height) } },
                ) {
                    LumaIconButton(LumaIcon.Photo, stringResource(R.string.camera_gallery), onOpenGallery)
                    when {
                        badge.processing > 0 -> BusyBadge(Modifier.align(Alignment.TopEnd).offset(6.dp, (-4).dp), badgeSize = 18.dp)
                        badge.unseen > 0 -> NewBadge(Modifier.align(Alignment.TopEnd).offset(10.dp, (-8).dp), badgeSize = 26.dp)
                    }
                }
                LumaIconButton(
                    LumaIcon.Settings, stringResource(R.string.camera_settings_title),
                    {
                        if (isRecording) {
                            toast.show(ctx.getString(R.string.camera_settings_stop_recording))
                        } else {
                            cancelCountdown()
                            settingsOpen = true
                        }
                    },
                    modifier = Modifier.graphicsLayer { rotationZ = upright },
                )
            }

            if (isRecording) {
                RecordingBadge(
                    recordingMs, upright,
                    Modifier.align(if (landscape) Alignment.Center else Alignment.TopCenter)
                        .then(if (landscape) Modifier else Modifier.statusBarsPadding().padding(top = RecBadgeTop)),
                )
            }

            // Name + hint: under the top bar in portrait, centred over the preview in landscape.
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
                Box(
                    Modifier.align(Alignment.Center).graphicsLayer { rotationZ = upright }
                        .clip(LumaShapes.Circle).background(Color.Black.copy(alpha = 0.68f))
                        .clickable(onClickLabel = stringResource(R.string.camera_countdown_cancel, countdown), onClick = ::cancelCountdown)
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                ) {
                    Text(countdown.toString(), style = LumaType.CamName, color = Color.White)
                }
            }
            GenieOverlay(genie)
        }

        if (settingsOpen) {
            CameraSettingsDialog(preferences, onUpdatePreferences) { settingsOpen = false }
        }
        if (showRemoteAiConsent) {
            AlertDialog(
                onDismissRequest = { showRemoteAiConsent = false },
                title = { Text(stringResource(R.string.camera_remote_consent_title)) },
                text = { Text(stringResource(R.string.camera_remote_consent_message)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            scope.launch {
                                if (graph.updateRemoteAiConsent(true)) showRemoteAiConsent = false
                                else toast.show(ctx.getString(R.string.camera_remote_consent_unavailable))
                            }
                        },
                    ) { Text(stringResource(R.string.camera_remote_consent_accept)) }
                },
                dismissButton = {
                    TextButton(onClick = { showRemoteAiConsent = false }) {
                        Text(stringResource(R.string.camera_remote_consent_cancel))
                    }
                },
            )
        }
    }
}
