package com.luma.feature.gallery

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.luma.core.common.LumaError
import com.luma.core.common.LumaResult
import com.luma.core.common.fail
import com.luma.core.common.runLuma
import com.luma.core.creation.architect.CameraDesign
import com.luma.core.creation.tools.AssetSpec
import com.luma.core.data.di.LumaGraph
import com.luma.core.data.repository.LocalStickerAssetImporter
import com.luma.core.designsystem.LightGallerySurface
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LocalLumaToast
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconButton
import com.luma.core.designsystem.LumaType
import com.luma.core.designsystem.PrimaryPillButton
import com.luma.core.designsystem.SectionTitle
import com.luma.core.model.Limits
import com.luma.core.model.camera.AssetKind
import com.luma.core.ui.R as UiR
import com.luma.core.ui.localizedText
import com.luma.core.workflow.LocalStickerWorkflowFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class StickerMaterial(
    val drawableRes: Int,
    val labelRes: Int,
    val kind: AssetKind,
)

private data class SelectedSticker(val assetId: Long, val bundleKey: Int?, val label: String)

private val stickerBackgrounds = listOf(
    StickerMaterial(R.drawable.sticker_background_beach, R.string.sticker_camera_beach, AssetKind.BACKGROUND),
    StickerMaterial(R.drawable.sticker_background_ocean, R.string.sticker_camera_ocean, AssetKind.BACKGROUND),
    StickerMaterial(R.drawable.sticker_background_lake, R.string.sticker_camera_lake, AssetKind.BACKGROUND),
    StickerMaterial(R.drawable.sticker_background_mountain, R.string.sticker_camera_mountain, AssetKind.BACKGROUND),
)

private val stickerOverlays = listOf(
    StickerMaterial(R.drawable.sticker_overlay_petals, R.string.sticker_camera_petals, AssetKind.DECORATION),
    StickerMaterial(R.drawable.sticker_overlay_sparkles, R.string.sticker_camera_sparkles, AssetKind.DECORATION),
)

@Composable
fun CreateCameraScreen(graph: LumaGraph, onBack: () -> Unit, onCreated: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalLumaToast.current
    val palette = LocalLumaPalette.current
    val scope = rememberCoroutineScope()
    val draftKey = remember { graph.creation.newDraftKey() }
    val bundleAssetIds = remember { mutableStateMapOf<Int, Long>() }
    val selectedOverlays = remember { mutableStateListOf<SelectedSticker>() }
    var backgroundAssetId by remember { mutableStateOf<Long?>(null) }
    var backgroundName by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }

    val backgroundPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                when (val result = runLuma {
                    LocalStickerAssetImporter(graph.store, graph.assets)
                        .importSticker(uri, AssetKind.BACKGROUND, draftKey)
                }) {
                    is LumaResult.Ok -> {
                        backgroundAssetId = result.value.id
                        backgroundName = context.getString(R.string.sticker_camera_gallery_background)
                    }
                    is LumaResult.Err -> toast.show(result.error.localizedText(context))
                }
            }
        }
    }

    val overlayPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                when (val result = runLuma {
                    LocalStickerAssetImporter(graph.store, graph.assets)
                        .importSticker(uri, AssetKind.DECORATION, draftKey)
                }) {
                    is LumaResult.Ok -> selectedOverlays += SelectedSticker(
                        assetId = result.value.id,
                        bundleKey = null,
                        label = context.getString(R.string.sticker_camera_gallery_sticker),
                    )
                    is LumaResult.Err -> toast.show(result.error.localizedText(context))
                }
            }
        }
    }

    LightGallerySurface {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LumaIconButton(
                    LumaIcon.Back,
                    stringResource(UiR.string.action_back),
                    onBack,
                    background = palette.card,
                    tint = palette.ink,
                )
                Text(stringResource(R.string.sticker_camera_title), style = LumaType.PageTitle, color = palette.ink)
            }

            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    stringResource(R.string.sticker_camera_intro),
                    style = LumaType.Body,
                    color = palette.mute,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                SectionTitle(stringResource(R.string.sticker_camera_background_section))
                stickerBackgrounds.forEach { material ->
                    val selected = backgroundName == context.getString(material.labelRes)
                    MaterialOption(
                        material = material,
                        selected = selected,
                        onClick = {
                            scope.launch {
                                val result = runLuma {
                                    val id = bundleAssetIds[material.drawableRes]
                                        ?: saveBundledMaterial(
                                            context = context,
                                            graph = graph,
                                            material = material,
                                            draftKey = draftKey,
                                        ).also { bundleAssetIds[material.drawableRes] = it }
                                    id
                                }
                                when (result) {
                                    is LumaResult.Ok -> {
                                        backgroundAssetId = result.value
                                        backgroundName = context.getString(material.labelRes)
                                    }
                                    is LumaResult.Err -> toast.show(result.error.localizedText(context))
                                }
                            }
                        },
                    )
                }
                MaterialAction(
                    label = stringResource(R.string.sticker_camera_choose_background),
                    onClick = {
                        backgroundPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                )
                if (backgroundName.isNotBlank()) {
                    Text(
                        stringResource(R.string.sticker_camera_background_selected, backgroundName),
                        style = LumaType.Caption,
                        color = palette.accent,
                    )
                }

                SectionTitle(stringResource(R.string.sticker_camera_overlay_section))
                stickerOverlays.forEach { material ->
                    val selected = selectedOverlays.any { it.bundleKey == material.drawableRes }
                    MaterialOption(
                        material = material,
                        selected = selected,
                        onClick = {
                            val existing = selectedOverlays.indexOfFirst { it.bundleKey == material.drawableRes }
                            if (existing >= 0) {
                                selectedOverlays.removeAt(existing)
                            } else {
                                scope.launch {
                                    val result = runLuma {
                                        val id = bundleAssetIds[material.drawableRes]
                                            ?: saveBundledMaterial(
                                                context = context,
                                                graph = graph,
                                                material = material,
                                                draftKey = draftKey,
                                            ).also { bundleAssetIds[material.drawableRes] = it }
                                        id
                                    }
                                    when (result) {
                                        is LumaResult.Ok -> selectedOverlays += SelectedSticker(
                                            assetId = result.value,
                                            bundleKey = material.drawableRes,
                                            label = context.getString(material.labelRes),
                                        )
                                        is LumaResult.Err -> toast.show(result.error.localizedText(context))
                                    }
                                }
                            }
                        },
                    )
                }
                MaterialAction(
                    label = stringResource(R.string.sticker_camera_add_gallery_sticker),
                    onClick = {
                        overlayPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                )
                selectedOverlays.filter { it.bundleKey == null }.forEach { sticker ->
                    Text(
                        sticker.label,
                        style = LumaType.Caption,
                        color = palette.accent,
                    )
                }
                Text(
                    stringResource(R.string.sticker_camera_transparency_hint),
                    style = LumaType.Caption,
                    color = palette.mute,
                )

                SectionTitle(stringResource(R.string.sticker_camera_name))
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(palette.card).padding(14.dp),
                ) {
                    if (name.isEmpty()) {
                        Text(
                            stringResource(R.string.sticker_camera_name_hint, Limits.CAMERA_NAME_MAX),
                            style = LumaType.Body,
                            color = palette.mute,
                        )
                    }
                    BasicTextField(
                        value = name,
                        onValueChange = { if (it.length <= Limits.CAMERA_NAME_MAX) name = it },
                        singleLine = true,
                        textStyle = LumaType.Body.copy(color = palette.ink),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            PrimaryPillButton(
                stringResource(R.string.sticker_camera_save),
                onClick = {
                    val backgroundId = backgroundAssetId ?: return@PrimaryPillButton
                    if (saving) return@PrimaryPillButton
                    saving = true
                    val design = CameraDesign(
                        name = name.trim(),
                        description = context.getString(R.string.sticker_camera_description),
                        workflow = LocalStickerWorkflowFactory.create(
                            backgroundAssetId = backgroundId,
                            overlayAssetIds = selectedOverlays.map(SelectedSticker::assetId),
                        ),
                    )
                    scope.launch {
                        try {
                            when (val result = graph.creation.save(name, design, design.description, draftKey)) {
                                is LumaResult.Ok -> {
                                    toast.show(context.getString(R.string.sticker_camera_done))
                                    onCreated()
                                }
                                is LumaResult.Err -> toast.show(result.error.localizedText(context))
                            }
                        } finally {
                            saving = false
                        }
                    }
                },
                enabled = backgroundAssetId != null && name.isNotBlank() && !saving,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 16.dp),
            )
        }
    }
}

@Composable
private fun MaterialOption(material: StickerMaterial, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalLumaPalette.current
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(palette.card)
            .border(
                width = if (selected) 2.dp else 0.dp,
                color = if (selected) palette.accent else palette.card,
                shape = RoundedCornerShape(18.dp),
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Image(
            painter = painterResource(material.drawableRes),
            contentDescription = stringResource(material.labelRes),
            modifier = Modifier.size(58.dp).clip(RoundedCornerShape(12.dp)),
            contentScale = ContentScale.Crop,
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(material.labelRes), style = LumaType.Button, color = palette.ink)
            Text(
                stringResource(
                    if (material.kind == AssetKind.BACKGROUND) {
                        R.string.sticker_camera_background_type
                    } else {
                        R.string.sticker_camera_overlay_type
                    },
                ),
                style = LumaType.Caption,
                color = palette.mute,
            )
        }
    }
}

@Composable
private fun MaterialAction(label: String, onClick: () -> Unit) {
    val palette = LocalLumaPalette.current
    Box(
        Modifier.fillMaxWidth().height(48.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(palette.glass)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(label, style = LumaType.Button, color = palette.accent)
    }
}

private suspend fun saveBundledMaterial(
    context: Context,
    graph: LumaGraph,
    material: StickerMaterial,
    draftKey: String,
): Long = withContext(Dispatchers.IO) {
    val drawable = context.getDrawable(material.drawableRes) ?: fail(LumaError.READ_FAILED)
    val bitmap: Bitmap = drawable.toBitmap()
    try {
        graph.assets.save(
            bitmap = bitmap,
            spec = AssetSpec(
                kind = material.kind,
                style = "local_sticker",
                description = context.getString(material.labelRes),
                width = bitmap.width,
                height = bitmap.height,
            ),
            adapterKey = "bundled",
            draftKey = draftKey,
        ).id
    } finally {
        bitmap.recycle()
    }
}
