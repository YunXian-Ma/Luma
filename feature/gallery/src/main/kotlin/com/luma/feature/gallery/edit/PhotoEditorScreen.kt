package com.luma.feature.gallery.edit

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.luma.core.common.LumaResult
import com.luma.core.data.di.LumaGraph
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LocalLumaToast
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconButton
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.model.edit.CropAspect
import com.luma.core.model.edit.EditBlurMode
import com.luma.core.model.edit.EditFilterPreset
import com.luma.core.model.edit.PhotoEditParams
import com.luma.core.ui.localizedText
import com.luma.feature.gallery.R
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import com.luma.core.ui.R as UiR

private enum class AdjustField { BRIGHTNESS, CONTRAST, SATURATION, TEMPERATURE, TINT }
private enum class GeometrySliderField { STRAIGHTEN, PERSPECTIVE_V, PERSPECTIVE_H }
private enum class CropHandle { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, MOVE }

@Composable
fun PhotoEditorScreen(
    graph: LumaGraph,
    setId: Long,
    assetId: Long,
    onBack: () -> Unit,
    onSaved: () -> Unit,
) {
    val vm: PhotoEditorViewModel = viewModel(
        key = "editor-$setId-$assetId",
        factory = PhotoEditorViewModel.Factory(graph, setId, assetId),
    )
    val ctx = LocalContext.current
    val toast = LocalLumaToast.current
    val palette = LocalLumaPalette.current
    val params by vm.params.collectAsState()
    val activeTab by vm.activeTab.collectAsState()
    val previewBitmap by vm.previewBitmap.collectAsState()
    val originalBitmap by vm.originalBitmap.collectAsState()
    val loadFailed by vm.loadFailed.collectAsState()
    val saving by vm.saving.collectAsState()
    val portraitState by vm.portraitState.collectAsState()

    var comparingOriginal by remember { mutableStateOf(false) }
    var activeAdjust by remember { mutableStateOf(AdjustField.BRIGHTNESS) }
    var activeGeomSlider by remember { mutableStateOf(GeometrySliderField.STRAIGHTEN) }

    Column(
        Modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        listOf(palette.nightTop, palette.nightMid, palette.nightBottom),
                        center = Offset(size.width / 2, size.height * 0.35f),
                        radius = size.maxDimension * 0.8f,
                    ),
                )
            }
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        EditorTopBar(
            canReset = !params.isIdentity,
            saving = saving,
            comparingOriginal = comparingOriginal,
            onBack = onBack,
            onReset = vm::reset,
            onToggleCompare = { comparingOriginal = !comparingOriginal },
            onSave = {
                vm.save { result ->
                    when (result) {
                        is LumaResult.Ok -> {
                            toast.show(ctx.getString(R.string.editor_saved))
                            onSaved()
                        }
                        is LumaResult.Err -> {
                            toast.show(ctx.getString(R.string.editor_save_failed, result.error.localizedText(ctx)))
                        }
                    }
                }
            },
        )

        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            val shown = if (comparingOriginal) originalBitmap else previewBitmap
            when {
                loadFailed -> Text(stringResource(R.string.editor_load_failed), style = LumaType.Body, color = palette.mute)
                shown == null -> CircularProgressIndicator(color = palette.accent)
                else -> EditorPreviewStage(
                    bitmap = shown,
                    params = params,
                    activeTab = activeTab,
                    comparingOriginal = comparingOriginal,
                    onCropChange = { l, t, r, b ->
                        vm.updateParams { it.copy(cropLeft = l, cropTop = t, cropRight = r, cropBottom = b) }
                    },
                    onBlurCenterChange = { cx, cy ->
                        vm.updateParams { it.copy(blurCenterX = cx, blurCenterY = cy) }
                    },
                )
            }
        }

        Column(
            Modifier
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.42f), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .padding(top = 12.dp, bottom = 10.dp),
        ) {
            when (activeTab) {
                EditorTab.CROP -> CropControls(
                    params = params,
                    activeSlider = activeGeomSlider,
                    onSelectSlider = { activeGeomSlider = it },
                    onSelectAspect = vm::setCropAspect,
                    onRotate90 = vm::rotate90,
                    onToggleFlip = vm::toggleFlip,
                    onUpdateParams = vm::updateParams,
                )
                EditorTab.ADJUST -> AdjustControls(
                    params = params,
                    activeField = activeAdjust,
                    onSelectField = { activeAdjust = it },
                    onUpdateParams = vm::updateParams,
                )
                EditorTab.FILTER -> FilterControls(
                    params = params,
                    onSelectPreset = vm::selectFilter,
                    onUpdateParams = vm::updateParams,
                )
                EditorTab.BLUR -> BlurControls(
                    params = params,
                    onSelectMode = vm::setBlurMode,
                    onUpdateParams = vm::updateParams,
                )
                EditorTab.PORTRAIT -> PortraitBlurControls(
                    params = params,
                    portraitState = portraitState,
                    onToggle = { enabled ->
                        vm.setBlurMode(if (enabled) EditBlurMode.PORTRAIT_BG else EditBlurMode.NONE)
                    },
                    onUpdateParams = vm::updateParams,
                )
            }

            Spacer(Modifier.height(10.dp))
            EditorTabBar(activeTab = activeTab, onSelect = vm::selectTab)
        }
    }
}

@Composable
private fun EditorTopBar(
    canReset: Boolean,
    saving: Boolean,
    comparingOriginal: Boolean,
    onBack: () -> Unit,
    onReset: () -> Unit,
    onToggleCompare: () -> Unit,
    onSave: () -> Unit,
) {
    val palette = LocalLumaPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LumaIconButton(LumaIcon.Close, stringResource(UiR.string.action_back), onBack)
        Spacer(Modifier.weight(1f))
        if (canReset) {
            Text(
                stringResource(R.string.editor_reset),
                style = LumaType.Button,
                color = Color.White.copy(alpha = 0.85f),
                modifier = Modifier
                    .clip(LumaShapes.Pill)
                    .clickable(onClick = onReset)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
        Text(
            stringResource(R.string.editor_compare),
            style = LumaType.Button,
            color = if (comparingOriginal) LumaColors.Brass else Color.White.copy(alpha = 0.85f),
            modifier = Modifier
                .clip(LumaShapes.Pill)
                .background(if (comparingOriginal) Color.White.copy(alpha = 0.14f) else Color.Transparent)
                .clickable(onClick = onToggleCompare)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            if (saving) stringResource(R.string.editor_saving) else stringResource(R.string.editor_save),
            style = LumaType.Button.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
            modifier = Modifier
                .clip(LumaShapes.Pill)
                .background(palette.accent)
                .clickable(enabled = !saving, onClick = onSave)
                .padding(horizontal = 18.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun EditorPreviewStage(
    bitmap: Bitmap,
    params: PhotoEditParams,
    activeTab: EditorTab,
    comparingOriginal: Boolean,
    onCropChange: (Float, Float, Float, Float) -> Unit,
    onBlurCenterChange: (Float, Float) -> Unit,
) {
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val boxW = with(density) { maxWidth.toPx() }
        val boxH = with(density) { maxHeight.toPx() }
        val imgAspect = bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1)
        val boxAspect = boxW / boxH.coerceAtLeast(1f)
        val drawW = if (imgAspect > boxAspect) boxW else boxH * imgAspect
        val drawH = if (imgAspect > boxAspect) boxW / imgAspect else boxH
        val drawWDp = with(density) { drawW.toDp() }
        val drawHDp = with(density) { drawH.toDp() }

        Box(Modifier.size(drawWDp, drawHDp)) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize(),
            )

            if (!comparingOriginal && activeTab == EditorTab.CROP) {
                CropOverlay(
                    left = params.cropLeft,
                    top = params.cropTop,
                    right = params.cropRight,
                    bottom = params.cropBottom,
                    onChange = onCropChange,
                )
            } else if (!comparingOriginal && activeTab == EditorTab.BLUR && (params.blurMode == EditBlurMode.LOCAL || params.blurMode == EditBlurMode.RADIAL)) {
                BlurFocusOverlay(
                    cx = params.blurCenterX,
                    cy = params.blurCenterY,
                    radius = params.blurRadius,
                    showRadiusRing = params.blurMode == EditBlurMode.LOCAL,
                    onChange = onBlurCenterChange,
                )
            }
        }
    }
}

@Composable
private fun CropOverlay(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    onChange: (Float, Float, Float, Float) -> Unit,
) {
    var activeHandle by remember { mutableStateOf<CropHandle?>(null) }
    Canvas(
        Modifier
            .fillMaxSize()
            .pointerInput(left, top, right, bottom) {
                detectDragGestures(
                    onDragStart = { pos ->
                        val nx = pos.x / size.width
                        val ny = pos.y / size.height
                        val tol = 0.09f
                        activeHandle = when {
                            abs(nx - left) < tol && abs(ny - top) < tol -> CropHandle.TOP_LEFT
                            abs(nx - right) < tol && abs(ny - top) < tol -> CropHandle.TOP_RIGHT
                            abs(nx - left) < tol && abs(ny - bottom) < tol -> CropHandle.BOTTOM_LEFT
                            abs(nx - right) < tol && abs(ny - bottom) < tol -> CropHandle.BOTTOM_RIGHT
                            nx in left..right && ny in top..bottom -> CropHandle.MOVE
                            else -> null
                        }
                    },
                    onDragEnd = { activeHandle = null },
                    onDragCancel = { activeHandle = null },
                ) { change, drag ->
                    change.consume()
                    val dx = drag.x / size.width
                    val dy = drag.y / size.height
                    val minSpan = 0.15f
                    var l = left
                    var t = top
                    var r = right
                    var b = bottom
                    when (activeHandle) {
                        CropHandle.TOP_LEFT -> {
                            l = (l + dx).coerceIn(0f, r - minSpan)
                            t = (t + dy).coerceIn(0f, b - minSpan)
                        }
                        CropHandle.TOP_RIGHT -> {
                            r = (r + dx).coerceIn(l + minSpan, 1f)
                            t = (t + dy).coerceIn(0f, b - minSpan)
                        }
                        CropHandle.BOTTOM_LEFT -> {
                            l = (l + dx).coerceIn(0f, r - minSpan)
                            b = (b + dy).coerceIn(t + minSpan, 1f)
                        }
                        CropHandle.BOTTOM_RIGHT -> {
                            r = (r + dx).coerceIn(l + minSpan, 1f)
                            b = (b + dy).coerceIn(t + minSpan, 1f)
                        }
                        CropHandle.MOVE -> {
                            val w = r - l
                            val h = b - t
                            l = (l + dx).coerceIn(0f, 1f - w)
                            t = (t + dy).coerceIn(0f, 1f - h)
                            r = l + w
                            b = t + h
                        }
                        null -> Unit
                    }
                    onChange(l, t, r, b)
                }
            },
    ) {
        val w = size.width
        val h = size.height
        val cl = left * w
        val ct = top * h
        val cr = right * w
        val cb = bottom * h
        val mask = Color.Black.copy(alpha = 0.55f)
        drawRect(mask, Offset.Zero, Size(w, ct))
        drawRect(mask, Offset(0f, cb), Size(w, h - cb))
        drawRect(mask, Offset(0f, ct), Size(cl, cb - ct))
        drawRect(mask, Offset(cr, ct), Size(w - cr, cb - ct))

        drawRect(Color.White, Offset(cl, ct), Size(cr - cl, cb - ct), style = Stroke(width = 2.dp.toPx()))
        val thirdW = (cr - cl) / 3f
        val thirdH = (cb - ct) / 3f
        for (i in 1..2) {
            drawLine(Color.White.copy(alpha = 0.4f), Offset(cl + thirdW * i, ct), Offset(cl + thirdW * i, cb), strokeWidth = 1.dp.toPx())
            drawLine(Color.White.copy(alpha = 0.4f), Offset(cl, ct + thirdH * i), Offset(cr, ct + thirdH * i), strokeWidth = 1.dp.toPx())
        }
        val rHandle = 6.dp.toPx()
        listOf(Offset(cl, ct), Offset(cr, ct), Offset(cl, cb), Offset(cr, cb)).forEach { pt ->
            drawCircle(LumaColors.Brass, radius = rHandle, center = pt)
        }
    }
}

@Composable
private fun BlurFocusOverlay(
    cx: Float,
    cy: Float,
    radius: Float,
    showRadiusRing: Boolean,
    onChange: (Float, Float) -> Unit,
) {
    Canvas(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    onChange(
                        (pos.x / size.width).coerceIn(0.05f, 0.95f),
                        (pos.y / size.height).coerceIn(0.05f, 0.95f),
                    )
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    onChange(
                        (change.position.x / size.width).coerceIn(0.05f, 0.95f),
                        (change.position.y / size.height).coerceIn(0.05f, 0.95f),
                    )
                }
            },
    ) {
        val center = Offset(cx * size.width, cy * size.height)
        if (showRadiusRing) {
            val rPx = radius * min(size.width, size.height)
            drawCircle(Color.White.copy(alpha = 0.7f), radius = rPx, center = center, style = Stroke(width = 1.5.dp.toPx()))
        }
        drawCircle(LumaColors.Brass, radius = 6.dp.toPx(), center = center)
        drawCircle(Color.White, radius = 12.dp.toPx(), center = center, style = Stroke(width = 1.5.dp.toPx()))
    }
}

@Composable
private fun CropControls(
    params: PhotoEditParams,
    activeSlider: GeometrySliderField,
    onSelectSlider: (GeometrySliderField) -> Unit,
    onSelectAspect: (CropAspect) -> Unit,
    onRotate90: () -> Unit,
    onToggleFlip: () -> Unit,
    onUpdateParams: ((PhotoEditParams) -> PhotoEditParams) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OptionChip(stringResource(R.string.editor_rotate_90), selected = false, onClick = onRotate90)
            OptionChip(stringResource(R.string.editor_flip), selected = params.flipHorizontal, onClick = onToggleFlip)
            CropAspect.entries.forEach { aspect ->
                val label = when (aspect) {
                    CropAspect.FREE -> stringResource(R.string.editor_aspect_free)
                    CropAspect.SQUARE -> stringResource(R.string.editor_aspect_1_1)
                    CropAspect.RATIO_4_3 -> stringResource(R.string.editor_aspect_4_3)
                    CropAspect.RATIO_3_4 -> stringResource(R.string.editor_aspect_3_4)
                    CropAspect.RATIO_16_9 -> stringResource(R.string.editor_aspect_16_9)
                    CropAspect.RATIO_9_16 -> stringResource(R.string.editor_aspect_9_16)
                }
                OptionChip(label, selected = params.cropAspect == aspect, onClick = { onSelectAspect(aspect) })
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OptionChip(stringResource(R.string.editor_straighten), activeSlider == GeometrySliderField.STRAIGHTEN) {
                onSelectSlider(GeometrySliderField.STRAIGHTEN)
            }
            OptionChip(stringResource(R.string.editor_perspective_v), activeSlider == GeometrySliderField.PERSPECTIVE_V) {
                onSelectSlider(GeometrySliderField.PERSPECTIVE_V)
            }
            OptionChip(stringResource(R.string.editor_perspective_h), activeSlider == GeometrySliderField.PERSPECTIVE_H) {
                onSelectSlider(GeometrySliderField.PERSPECTIVE_H)
            }
        }
        when (activeSlider) {
            GeometrySliderField.STRAIGHTEN -> LabeledSlider(
                label = stringResource(R.string.editor_straighten),
                value = params.straightenDeg,
                range = -45f..45f,
                display = "${params.straightenDeg.roundToInt()}°",
                onValueChange = { v -> onUpdateParams { it.copy(straightenDeg = v) } },
            )
            GeometrySliderField.PERSPECTIVE_V -> LabeledSlider(
                label = stringResource(R.string.editor_perspective_v),
                value = params.perspectiveVertical,
                range = -1f..1f,
                display = "${(params.perspectiveVertical * 100).roundToInt()}",
                onValueChange = { v -> onUpdateParams { it.copy(perspectiveVertical = v) } },
            )
            GeometrySliderField.PERSPECTIVE_H -> LabeledSlider(
                label = stringResource(R.string.editor_perspective_h),
                value = params.perspectiveHorizontal,
                range = -1f..1f,
                display = "${(params.perspectiveHorizontal * 100).roundToInt()}",
                onValueChange = { v -> onUpdateParams { it.copy(perspectiveHorizontal = v) } },
            )
        }
    }
}

@Composable
private fun AdjustControls(
    params: PhotoEditParams,
    activeField: AdjustField,
    onSelectField: (AdjustField) -> Unit,
    onUpdateParams: ((PhotoEditParams) -> PhotoEditParams) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OptionChip(stringResource(R.string.editor_brightness), activeField == AdjustField.BRIGHTNESS) { onSelectField(AdjustField.BRIGHTNESS) }
            OptionChip(stringResource(R.string.editor_contrast), activeField == AdjustField.CONTRAST) { onSelectField(AdjustField.CONTRAST) }
            OptionChip(stringResource(R.string.editor_saturation), activeField == AdjustField.SATURATION) { onSelectField(AdjustField.SATURATION) }
            OptionChip(stringResource(R.string.editor_temperature), activeField == AdjustField.TEMPERATURE) { onSelectField(AdjustField.TEMPERATURE) }
            OptionChip(stringResource(R.string.editor_tint), activeField == AdjustField.TINT) { onSelectField(AdjustField.TINT) }
        }
        when (activeField) {
            AdjustField.BRIGHTNESS -> LabeledSlider(
                label = stringResource(R.string.editor_brightness),
                value = params.brightness,
                range = -0.5f..0.5f,
                display = "${(params.brightness * 200).roundToInt()}",
                onValueChange = { v -> onUpdateParams { it.copy(brightness = v) } },
            )
            AdjustField.CONTRAST -> LabeledSlider(
                label = stringResource(R.string.editor_contrast),
                value = params.contrast,
                range = 0.5f..1.8f,
                display = "${((params.contrast - 1f) * 100).roundToInt()}",
                onValueChange = { v -> onUpdateParams { it.copy(contrast = v) } },
            )
            AdjustField.SATURATION -> LabeledSlider(
                label = stringResource(R.string.editor_saturation),
                value = params.saturation,
                range = 0f..2f,
                display = "${((params.saturation - 1f) * 100).roundToInt()}",
                onValueChange = { v -> onUpdateParams { it.copy(saturation = v) } },
            )
            AdjustField.TEMPERATURE -> LabeledSlider(
                label = stringResource(R.string.editor_temperature),
                value = params.temperature,
                range = -1f..1f,
                display = "${(params.temperature * 100).roundToInt()}",
                onValueChange = { v -> onUpdateParams { it.copy(temperature = v) } },
            )
            AdjustField.TINT -> LabeledSlider(
                label = stringResource(R.string.editor_tint),
                value = params.tint,
                range = -1f..1f,
                display = "${(params.tint * 100).roundToInt()}",
                onValueChange = { v -> onUpdateParams { it.copy(tint = v) } },
            )
        }
    }
}

@Composable
private fun FilterControls(
    params: PhotoEditParams,
    onSelectPreset: (EditFilterPreset) -> Unit,
    onUpdateParams: ((PhotoEditParams) -> PhotoEditParams) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            EditFilterPreset.entries.forEach { preset ->
                val label = when (preset) {
                    EditFilterPreset.ORIGINAL -> stringResource(R.string.editor_filter_original)
                    EditFilterPreset.FILM -> stringResource(R.string.editor_filter_film)
                    EditFilterPreset.BW -> stringResource(R.string.editor_filter_bw)
                    EditFilterPreset.VINTAGE -> stringResource(R.string.editor_filter_vintage)
                    EditFilterPreset.CINEMA -> stringResource(R.string.editor_filter_cinema)
                    EditFilterPreset.LUT_FRESH -> stringResource(R.string.editor_filter_fresh)
                    EditFilterPreset.LUT_CYBER -> stringResource(R.string.editor_filter_cyber)
                }
                OptionChip(label, selected = params.filterPreset == preset) { onSelectPreset(preset) }
            }
        }
        if (params.filterPreset != EditFilterPreset.ORIGINAL) {
            LabeledSlider(
                label = stringResource(R.string.editor_intensity),
                value = params.filterIntensity,
                range = 0f..1f,
                display = "${(params.filterIntensity * 100).roundToInt()}%",
                onValueChange = { v -> onUpdateParams { it.copy(filterIntensity = v) } },
            )
        }
    }
}

@Composable
private fun BlurControls(
    params: PhotoEditParams,
    onSelectMode: (EditBlurMode) -> Unit,
    onUpdateParams: ((PhotoEditParams) -> PhotoEditParams) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OptionChip(stringResource(R.string.editor_blur_off), params.blurMode == EditBlurMode.NONE) {
                onSelectMode(EditBlurMode.NONE)
            }
            OptionChip(stringResource(R.string.editor_blur_local), params.blurMode == EditBlurMode.LOCAL) {
                onSelectMode(EditBlurMode.LOCAL)
            }
            OptionChip(stringResource(R.string.editor_blur_radial), params.blurMode == EditBlurMode.RADIAL) {
                onSelectMode(EditBlurMode.RADIAL)
            }
        }
        if (params.blurMode == EditBlurMode.LOCAL || params.blurMode == EditBlurMode.RADIAL) {
            Text(stringResource(R.string.editor_blur_hint), style = LumaType.Tiny, color = Color.White.copy(alpha = 0.65f))
            LabeledSlider(
                label = stringResource(R.string.editor_blur_strength),
                value = params.blurStrength,
                range = 0f..1f,
                display = "${(params.blurStrength * 100).roundToInt()}%",
                onValueChange = { v -> onUpdateParams { it.copy(blurStrength = v) } },
            )
            if (params.blurMode == EditBlurMode.LOCAL) {
                LabeledSlider(
                    label = stringResource(R.string.editor_blur_radius),
                    value = params.blurRadius,
                    range = 0.08f..0.65f,
                    display = "${(params.blurRadius * 100).roundToInt()}%",
                    onValueChange = { v -> onUpdateParams { it.copy(blurRadius = v) } },
                )
            }
        }
    }
}

@Composable
private fun PortraitBlurControls(
    params: PhotoEditParams,
    portraitState: PortraitBlurState,
    onToggle: (Boolean) -> Unit,
    onUpdateParams: ((PhotoEditParams) -> PhotoEditParams) -> Unit,
) {
    val active = params.blurMode == EditBlurMode.PORTRAIT_BG
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.editor_portrait_enable), style = LumaType.Body, color = Color.White)
            Spacer(Modifier.weight(1f))
            Switch(
                checked = active,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = LumaColors.Brass),
            )
        }
        when (portraitState) {
            PortraitBlurState.DETECTING -> Text(
                stringResource(R.string.editor_portrait_detecting),
                style = LumaType.Tiny,
                color = LumaColors.Brass,
            )
            PortraitBlurState.NO_PERSON -> Text(
                stringResource(R.string.editor_portrait_no_person),
                style = LumaType.Tiny,
                color = Color(0xFFFFB4AB),
            )
            else -> Unit
        }
        if (active) {
            LabeledSlider(
                label = stringResource(R.string.editor_blur_strength),
                value = params.blurStrength,
                range = 0f..1f,
                display = "${(params.blurStrength * 100).roundToInt()}%",
                onValueChange = { v -> onUpdateParams { it.copy(blurStrength = v) } },
            )
        }
    }
}

@Composable
private fun EditorTabBar(activeTab: EditorTab, onSelect: (EditorTab) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        val tabs = listOf(
            EditorTab.CROP to R.string.editor_tab_crop,
            EditorTab.ADJUST to R.string.editor_tab_adjust,
            EditorTab.FILTER to R.string.editor_tab_filter,
            EditorTab.BLUR to R.string.editor_tab_blur,
            EditorTab.PORTRAIT to R.string.editor_tab_portrait,
        )
        tabs.forEach { (tab, labelRes) ->
            val selected = tab == activeTab
            Text(
                stringResource(labelRes),
                style = LumaType.Button.copy(
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                ),
                color = if (selected) LumaColors.Brass else Color.White.copy(alpha = 0.65f),
                modifier = Modifier
                    .clip(LumaShapes.Pill)
                    .background(if (selected) Color.White.copy(alpha = 0.12f) else Color.Transparent)
                    .clickable { onSelect(tab) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
    }
}

@Composable
private fun OptionChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        style = LumaType.Tiny.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
        color = if (selected) Color.Black else Color.White,
        modifier = Modifier
            .clip(LumaShapes.Pill)
            .background(if (selected) LumaColors.Brass else Color.White.copy(alpha = 0.12f))
            .border(1.dp, if (selected) LumaColors.Brass else Color.White.copy(alpha = 0.18f), LumaShapes.Pill)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    display: String,
    onValueChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = LumaType.Tiny, color = Color.White.copy(alpha = 0.8f))
            Spacer(Modifier.weight(1f))
            Text(display, style = LumaType.Tiny.copy(fontWeight = FontWeight.SemiBold), color = LumaColors.Brass)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = LumaColors.Brass,
                activeTrackColor = LumaColors.Brass,
                inactiveTrackColor = Color.White.copy(alpha = 0.2f),
            ),
        )
    }
}
