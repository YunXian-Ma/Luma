package com.luma.feature.camera.create

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.luma.core.creation.architect.CreationText
import com.luma.core.data.di.LumaGraph
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LocalLumaToast
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconButton
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.designsystem.PrimaryPillButton
import com.luma.core.designsystem.StatusDot
import com.luma.core.designsystem.glass
import com.luma.core.model.Limits
import com.luma.core.ui.R as UiR
import com.luma.core.ui.localizedText
import com.luma.feature.camera.R
import kotlinx.coroutines.launch

@Composable
fun CreateAiCameraScreen(graph: LumaGraph, onBack: () -> Unit, onCreated: () -> Unit) {
    val vm: CreateCameraViewModel = viewModel(factory = CreateCameraViewModel.Factory(graph))
    val context = LocalContext.current
    val toast = LocalLumaToast.current
    val palette = LocalLumaPalette.current
    val scope = rememberCoroutineScope()
    val state by vm.state.collectAsState()
    val referenceImagePath by vm.referenceImagePath.collectAsState()
    val saving by vm.saving.collectAsState()
    val remoteAiConsent by graph.remoteAiConsent.collectAsState()
    var brief by remember { mutableStateOf("") }
    var cameraName by remember { mutableStateOf("") }
    var showConsent by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.attachReferenceImage(uri) { error -> toast.show(error.localizedText(context)) }
    }

    val handleCreate = {
        when {
            !graph.remoteAiAvailable -> toast.show(context.getString(R.string.create_camera_ai_unavailable))
            !remoteAiConsent -> showConsent = true
            else -> {
                vm.send(brief)
                brief = ""
            }
        }
    }

    androidx.compose.foundation.layout.Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LumaIconButton(
                LumaIcon.Back,
                stringResource(UiR.string.action_back),
                onBack,
                background = palette.glass,
                tint = palette.ink,
            )
            Text(
                stringResource(R.string.create_camera_ai_title),
                style = LumaType.PageTitle,
                color = palette.ink,
                modifier = Modifier.weight(1f),
            )
            AiModeBadge(
                enabled = remoteAiConsent,
                available = graph.remoteAiAvailable,
                onClick = {
                    if (!graph.remoteAiAvailable) {
                        toast.show(context.getString(R.string.create_camera_ai_unavailable))
                    } else if (remoteAiConsent) {
                        scope.launch {
                            if (!graph.updateRemoteAiConsent(false)) {
                                toast.show(context.getString(R.string.create_camera_remote_consent_unavailable))
                            }
                        }
                    } else {
                        showConsent = true
                    }
                },
            )
        }

        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (state.design == null) {
                Text(
                    stringResource(R.string.create_camera_ai_explanation),
                    style = LumaType.Body,
                    color = palette.mute,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Column(
                    Modifier.fillMaxWidth().clip(LumaShapes.Make).background(palette.card).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        stringResource(R.string.create_camera_ai_brief_label),
                        style = LumaType.Section,
                        color = palette.ink,
                    )
                    Box(Modifier.fillMaxWidth().heightIn(min = 116.dp)) {
                        if (brief.isBlank()) {
                            Text(
                                stringResource(R.string.create_camera_input_hint),
                                style = LumaType.Body,
                                color = palette.mute,
                            )
                        }
                        BasicTextField(
                            value = brief,
                            onValueChange = { brief = it },
                            enabled = state.stage != Stage.WORKING,
                            textStyle = LumaType.Body.copy(color = palette.ink),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                referenceImagePath?.let { path ->
                    Row(
                        Modifier.fillMaxWidth().glass(LumaShapes.Make).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            stringResource(R.string.create_camera_reference_attached),
                            style = LumaType.Caption,
                            color = palette.ink,
                            modifier = Modifier.weight(1f),
                        )
                        LumaIconButton(
                            LumaIcon.Close,
                            stringResource(R.string.create_camera_remove_image),
                            vm::removeReferenceImage,
                            background = palette.glass,
                            tint = palette.ink,
                        )
                    }
                }

                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    LumaIconButton(
                        LumaIcon.Add,
                        stringResource(R.string.create_camera_attach_image),
                        { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        background = palette.glass,
                        tint = palette.ink,
                    )
                    PrimaryPillButton(
                        stringResource(R.string.create_camera_generate_prompt),
                        onClick = handleCreate,
                        enabled = brief.isNotBlank() && state.stage != Stage.WORKING,
                        modifier = Modifier.weight(1f),
                    )
                }

                state.items.filterIsInstance<ChatItem.Status>().lastOrNull()?.let { status ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatusDot(pulsing = state.stage == Stage.WORKING, size = 8)
                        Text(status.text.localized(), style = LumaType.Caption, color = palette.mute)
                    }
                }
                state.items.filterIsInstance<ChatItem.Error>().lastOrNull()?.let { error ->
                    Text(
                        error.error.localizedText(context),
                        style = LumaType.Body,
                        color = LumaColors.ErrorCoral,
                        modifier = Modifier.glass(LumaShapes.Make).padding(12.dp),
                    )
                }
            } else {
                val prompt = state.design?.workflow?.generationPrompt.orEmpty()
                Text(
                    stringResource(R.string.create_camera_prompt_ready),
                    style = LumaType.Section,
                    color = palette.ink,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Text(
                    prompt,
                    style = LumaType.Body,
                    color = palette.ink,
                    modifier = Modifier.fillMaxWidth().glass(LumaShapes.Make).padding(14.dp),
                )
                Text(
                    stringResource(R.string.create_camera_name_label),
                    style = LumaType.Section,
                    color = palette.ink,
                )
                Box(
                    Modifier.fillMaxWidth().clip(LumaShapes.Make).background(palette.card).padding(14.dp),
                ) {
                    if (cameraName.isEmpty()) {
                        Text(
                            stringResource(R.string.create_camera_name_hint, Limits.CAMERA_NAME_MAX),
                            style = LumaType.Body,
                            color = palette.mute,
                        )
                    }
                    BasicTextField(
                        value = cameraName,
                        onValueChange = { if (it.length <= Limits.CAMERA_NAME_MAX) cameraName = it },
                        singleLine = true,
                        textStyle = LumaType.Body.copy(color = palette.ink),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                PrimaryPillButton(
                    stringResource(R.string.create_camera_save),
                    onClick = {
                        vm.save(cameraName, onSaved = onCreated) { error ->
                            toast.show(error.localizedText(context))
                        }
                    },
                    enabled = cameraName.isNotBlank() && !saving,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                )
            }
        }
    }

    if (showConsent) {
        AlertDialog(
            onDismissRequest = { showConsent = false },
            title = { Text(stringResource(R.string.create_camera_remote_consent_title)) },
            text = { Text(stringResource(R.string.create_camera_remote_consent_message)) },
            confirmButton = {
                TextButton(onClick = {
                    showConsent = false
                    scope.launch {
                        if (!graph.updateRemoteAiConsent(true)) {
                            toast.show(context.getString(R.string.create_camera_remote_consent_unavailable))
                        }
                    }
                }) { Text(stringResource(R.string.create_camera_remote_consent_accept)) }
            },
            dismissButton = {
                TextButton(onClick = { showConsent = false }) {
                    Text(stringResource(R.string.create_camera_remote_consent_cancel))
                }
            },
        )
    }
}

@Composable
private fun AiModeBadge(enabled: Boolean, available: Boolean, onClick: () -> Unit) {
    val palette = LocalLumaPalette.current
    val label = when {
        !available -> R.string.create_camera_ai_unavailable_badge
        enabled -> R.string.create_camera_remote_badge
        else -> R.string.create_camera_ai_off_badge
    }
    Box(
        Modifier.clip(RoundedCornerShape(24.dp))
            .background(palette.accent.copy(alpha = 0.14f))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
        Text(stringResource(label), style = LumaType.Tiny, color = palette.accent, textAlign = TextAlign.Center)
    }
}

@Composable
private fun CreationText.localized(): String = when (this) {
    is CreationText.Literal -> text
    is CreationText.Key -> creationTextKeyRes(key)?.let { res ->
        if (args.isEmpty()) stringResource(res) else stringResource(res, *args.toTypedArray())
    } ?: key
}

private fun creationTextKeyRes(key: String): Int? = when (key) {
    "creation.question.style" -> R.string.creation_question_style
    "creation.thinking.understand" -> R.string.creation_thinking_understand
    "creation.thinking.compose" -> R.string.creation_thinking_compose
    "creation.style.anime-sakura" -> R.string.creation_style_anime_sakura
    "creation.style.cyber-neon" -> R.string.creation_style_cyber_neon
    "creation.style.energy-blue" -> R.string.creation_style_energy_blue
    "creation.style.retro-film" -> R.string.creation_style_retro_film
    else -> null
}
