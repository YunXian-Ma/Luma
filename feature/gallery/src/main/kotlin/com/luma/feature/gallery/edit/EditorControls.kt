package com.luma.feature.gallery.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.model.edit.CropAspect
import com.luma.core.model.edit.EditBlurMode
import com.luma.core.model.edit.EditFilterPreset
import com.luma.core.model.edit.PhotoEditParams
import com.luma.feature.gallery.R
import kotlin.math.roundToInt

internal enum class AdjustField { BRIGHTNESS, CONTRAST, SATURATION, TEMPERATURE, TINT }
internal enum class GeometrySliderField { STRAIGHTEN, PERSPECTIVE_V, PERSPECTIVE_H }

@Composable
internal fun CropControls(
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
internal fun AdjustControls(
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
internal fun FilterControls(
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
internal fun BlurControls(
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
internal fun PortraitBlurControls(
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
internal fun EditorTabBar(activeTab: EditorTab, onSelect: (EditorTab) -> Unit) {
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
