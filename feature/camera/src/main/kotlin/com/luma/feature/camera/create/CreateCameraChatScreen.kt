package com.luma.feature.camera.create

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.luma.core.data.di.LumaGraph
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LocalLumaToast
import com.luma.core.designsystem.LocalMedia
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconButton
import com.luma.core.designsystem.LumaIconGlyph
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.designsystem.PrimaryPillButton
import com.luma.core.designsystem.StatusDot
import com.luma.core.designsystem.glass
import com.luma.core.creation.architect.CreationText
import com.luma.core.model.Limits
import com.luma.core.ui.localizedText
import com.luma.core.ui.R as UiR
import com.luma.feature.camera.R
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The conversational replacement for the old base-camera picker: chat with a scripted architect
 * (always shown as "demo mode") to design a camera, see a trial shot, then save it. The old
 * color-grading-only flow stays reachable through [onManual].
 */
@Composable
fun CreateCameraChatScreen(graph: LumaGraph, onBack: () -> Unit, onCreated: () -> Unit, onManual: () -> Unit) {
    val vm: CreateCameraViewModel = viewModel(factory = CreateCameraViewModel.Factory(graph))
    val ctx = LocalContext.current
    val toast = LocalLumaToast.current
    val state by vm.state.collectAsState()
    val trial by vm.trial.collectAsState()
    val referenceImagePath by vm.referenceImagePath.collectAsState()
    val saving by vm.saving.collectAsState()
    val remoteAiConsent by graph.remoteAiConsent.collectAsState()
    var input by remember { mutableStateOf("") }
    var cameraName by remember { mutableStateOf("") }
    var showRemoteAiConsent by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(state.design) { state.design?.let { cameraName = it.name.take(Limits.CAMERA_NAME_MAX) } }
    LaunchedEffect(state.items.size) { if (state.items.isNotEmpty()) listState.animateScrollToItem(state.items.lastIndex) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.attachReferenceImage(uri) { error -> toast.show(error.localizedText(ctx)) }
    }

    fun sendInput(text: String) {
        vm.send(text)
        input = ""
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        ChatTopBar(
            onBack = onBack,
            remoteAiEnabled = remoteAiConsent,
            remoteAiAvailable = graph.remoteAiAvailable,
            onRemoteAiClick = {
                if (remoteAiConsent) {
                    scope.launch { graph.updateRemoteAiConsent(false) }
                } else {
                    showRemoteAiConsent = true
                }
            },
        )
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(state.items) { item -> ChatBubble(item, graph, onChoice = ::sendInput) }
            if (state.stage == Stage.PREVIEW) {
                item(key = "preview") {
                    PreviewCard(
                        trial = trial,
                        name = cameraName,
                        onNameChange = { if (it.length <= Limits.CAMERA_NAME_MAX) cameraName = it },
                        onRetryTrial = vm::retryTrial,
                        saving = saving,
                        onSave = { vm.save(cameraName, onSaved = onCreated) { error -> toast.show(error.localizedText(ctx)) } },
                    )
                }
            }
        }
        if (state.stage != Stage.PREVIEW && state.stage != Stage.SAVED) {
            InputBar(
                input = input,
                onInputChange = { input = it },
                referenceImagePath = referenceImagePath,
                resolveImage = graph.store::resolve,
                onAttach = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onRemoveImage = vm::removeReferenceImage,
                enabled = state.stage != Stage.WORKING,
                onSend = { if (input.isNotBlank()) sendInput(input) },
            )
        }
        ManualEntryLink(onManual)
    }
    if (showRemoteAiConsent) {
        AlertDialog(
            onDismissRequest = { showRemoteAiConsent = false },
            title = { Text(stringResource(R.string.create_camera_remote_consent_title)) },
            text = { Text(stringResource(R.string.create_camera_remote_consent_message)) },
            confirmButton = {
                TextButton(onClick = {
                    showRemoteAiConsent = false
                    scope.launch {
                        if (!graph.updateRemoteAiConsent(true)) {
                            toast.show(ctx.getString(R.string.create_camera_remote_consent_unavailable))
                        }
                    }
                }) { Text(stringResource(R.string.create_camera_remote_consent_accept)) }
            },
            dismissButton = {
                TextButton(onClick = { showRemoteAiConsent = false }) {
                    Text(stringResource(R.string.create_camera_remote_consent_cancel))
                }
            },
        )
    }
}

@Composable
private fun ChatTopBar(
    onBack: () -> Unit,
    remoteAiEnabled: Boolean,
    remoteAiAvailable: Boolean,
    onRemoteAiClick: () -> Unit,
) {
    val palette = LocalLumaPalette.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        LumaIconButton(LumaIcon.Back, stringResource(UiR.string.action_back), onBack, background = palette.glass, tint = palette.ink)
        Text(stringResource(R.string.create_camera_chat_title), style = LumaType.PageTitle, color = palette.ink, modifier = Modifier.weight(1f))
        AiModeBadge(remoteAiEnabled, remoteAiAvailable, onRemoteAiClick)
    }
}

@Composable
private fun AiModeBadge(remoteAiEnabled: Boolean, remoteAiAvailable: Boolean, onClick: () -> Unit) {
    val palette = LocalLumaPalette.current
    val label = if (remoteAiEnabled) R.string.create_camera_remote_badge else R.string.create_camera_demo_badge
    Box(
        Modifier.clip(LumaShapes.Pill)
            .background(palette.accent.copy(alpha = 0.14f))
            .clickable(enabled = remoteAiAvailable, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(stringResource(label), style = LumaType.Tiny, color = palette.accent)
    }
}

@Composable
private fun ChatBubble(item: ChatItem, graph: LumaGraph, onChoice: (String) -> Unit) {
    val palette = LocalLumaPalette.current
    when (item) {
        is ChatItem.User -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Text(
                item.text, style = LumaType.Body, color = Color.White,
                modifier = Modifier.widthIn(max = 280.dp).clip(LumaShapes.Make).background(palette.accent).padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
        is ChatItem.Status -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusDot(pulsing = true, size = 8)
            Text(item.text.localized(), style = LumaType.Caption, color = palette.mute)
        }
        is ChatItem.Tool -> ToolRow(item, graph)
        is ChatItem.Question -> QuestionBubble(item, onChoice)
        is ChatItem.Error -> Text(
            item.error.localizedText(), style = LumaType.Body, color = LumaColors.ErrorCoral,
            modifier = Modifier.glass(LumaShapes.Make).padding(12.dp),
        )
    }
}

@Composable
private fun ToolRow(item: ChatItem.Tool, graph: LumaGraph) {
    val palette = LocalLumaPalette.current
    val file by produceState<File?>(null, item.assetId) {
        value = item.assetId?.let { withContext(Dispatchers.IO) { graph.assets.file(it) } }
    }
    Row(
        Modifier.glass(LumaShapes.Make).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(40.dp).clip(LumaShapes.Make).background(palette.glassEdge.copy(alpha = 0.3f)), contentAlignment = Alignment.Center) {
            when {
                item.state == ChatItem.ToolState.DONE && file != null -> LocalMedia(file, Modifier.fillMaxSize())
                item.state == ChatItem.ToolState.RUNNING -> StatusDot(pulsing = true, size = 10)
                else -> LumaIconGlyph(LumaIcon.Close, palette.mute, size = 18.dp)
            }
        }
        Text(
            stringResource(
                when (item.state) {
                    ChatItem.ToolState.RUNNING -> R.string.create_camera_tool_running
                    ChatItem.ToolState.DONE -> R.string.create_camera_tool_done
                    ChatItem.ToolState.FAILED -> R.string.create_camera_tool_failed
                },
            ),
            style = LumaType.Caption, color = palette.mute,
        )
    }
}

@Composable
private fun QuestionBubble(item: ChatItem.Question, onChoice: (String) -> Unit) {
    val palette = LocalLumaPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(item.text.localized(), style = LumaType.Body, color = palette.ink, modifier = Modifier.glass(LumaShapes.Make).padding(12.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item.choices.forEach { choice ->
                val label = choice.localized()
                Box(
                    Modifier.clip(LumaShapes.Pill).border(1.dp, palette.accent.copy(alpha = 0.4f), LumaShapes.Pill)
                        .clickable(role = Role.Button) { onChoice(label) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) { Text(label, style = LumaType.Button.copy(fontSize = 13.sp), color = palette.accent) }
            }
        }
    }
}

@Composable
private fun PreviewCard(
    trial: TrialState,
    name: String,
    onNameChange: (String) -> Unit,
    onRetryTrial: () -> Unit,
    saving: Boolean,
    onSave: () -> Unit,
) {
    val palette = LocalLumaPalette.current
    Column(Modifier.fillMaxWidth().glass(LumaShapes.Sheet).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.create_camera_preview_title), style = LumaType.Section, color = palette.ink)
        Box(
            Modifier.fillMaxWidth().height(240.dp).clip(LumaShapes.Make).background(palette.glassEdge.copy(alpha = 0.3f)),
            contentAlignment = Alignment.Center,
        ) {
            when (trial) {
                is TrialState.Ready -> Image(trial.bitmap.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                is TrialState.Loading -> Text(stringResource(R.string.create_camera_trial_loading), style = LumaType.Caption, color = palette.mute)
                is TrialState.Failed -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(trial.error.localizedText(), style = LumaType.Caption, color = LumaColors.ErrorCoral)
                    Text(
                        stringResource(R.string.create_camera_trial_retry), style = LumaType.Button, color = palette.accent,
                        modifier = Modifier.clickable(role = Role.Button, onClick = onRetryTrial),
                    )
                }
                TrialState.Idle -> {}
            }
        }
        Text(stringResource(R.string.create_camera_name_label), style = LumaType.Section, color = palette.ink)
        Box(Modifier.fillMaxWidth().clip(LumaShapes.Make).background(palette.glass).padding(horizontal = 14.dp, vertical = 10.dp)) {
            if (name.isEmpty()) Text(stringResource(R.string.create_camera_name_hint, Limits.CAMERA_NAME_MAX), style = LumaType.Body, color = palette.mute)
            BasicTextField(name, onNameChange, singleLine = true, textStyle = LumaType.Body.copy(color = palette.ink), modifier = Modifier.fillMaxWidth())
        }
        PrimaryPillButton(
            stringResource(R.string.create_camera_save),
            onClick = onSave,
            enabled = name.isNotBlank() && !saving,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun InputBar(
    input: String,
    onInputChange: (String) -> Unit,
    referenceImagePath: String?,
    resolveImage: (String) -> File,
    onAttach: () -> Unit,
    onRemoveImage: () -> Unit,
    enabled: Boolean,
    onSend: () -> Unit,
) {
    val palette = LocalLumaPalette.current
    val removeDescription = stringResource(R.string.create_camera_remove_image)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        referenceImagePath?.let { path ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(44.dp).clip(LumaShapes.Make)) { LocalMedia(resolveImage(path), Modifier.fillMaxSize()) }
                Box(
                    Modifier.size(22.dp).clip(LumaShapes.Circle).background(palette.glass)
                        .clickable(role = Role.Button, onClick = onRemoveImage)
                        .semantics { contentDescription = removeDescription },
                    contentAlignment = Alignment.Center,
                ) { LumaIconGlyph(LumaIcon.Close, palette.mute, size = 12.dp) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LumaIconButton(
                LumaIcon.Add, stringResource(R.string.create_camera_attach_image), onAttach,
                background = palette.glass, tint = palette.ink,
            )
            Box(Modifier.weight(1f).clip(LumaShapes.Pill).background(palette.glass).padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (input.isEmpty()) Text(stringResource(R.string.create_camera_input_hint), style = LumaType.Body, color = palette.mute)
                BasicTextField(input, onInputChange, enabled = enabled, textStyle = LumaType.Body.copy(color = palette.ink), modifier = Modifier.fillMaxWidth())
            }
            Box(
                Modifier.height(44.dp)
                    .clip(LumaShapes.Pill)
                    .background(if (enabled && input.isNotBlank()) palette.accent else palette.accent.copy(alpha = 0.4f))
                    .clickable(enabled = enabled && input.isNotBlank(), role = Role.Button, onClick = onSend)
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.Center,
            ) { Text(stringResource(R.string.create_camera_send), style = LumaType.Button, color = Color.White) }
        }
    }
}

@Composable
private fun ManualEntryLink(onManual: () -> Unit) {
    val palette = LocalLumaPalette.current
    Text(
        stringResource(R.string.create_camera_manual_entry),
        style = LumaType.Caption,
        color = palette.accent,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onManual).padding(vertical = 10.dp),
    )
}

/** Resolves architect text: a literal shown as-is, or a key translated via [creationTextKeyRes] (unknown keys fall back to the raw key). */
@Composable
private fun CreationText.localized(): String = when (this) {
    is CreationText.Literal -> text
    is CreationText.Key -> creationTextKeyRes(key)?.let { res ->
        if (args.isEmpty()) stringResource(res) else stringResource(res, *args.toTypedArray())
    } ?: key
}

@StringRes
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
