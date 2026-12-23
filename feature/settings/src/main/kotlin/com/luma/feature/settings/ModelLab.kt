package com.luma.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.luma.core.creation.provider.ImageModelProfiles
import com.luma.core.creation.provider.ModelEndpointSettings
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LocalLumaToast
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconGlyph
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import kotlinx.coroutines.launch

private val LabMint = Color(0xFF7FE3C8)
private val LabInk = Color(0xFF0C1A18)

/** 实验室支持管理多个服务，只有当前服务参与生图。 */
@Composable
internal fun ModelLab(
    profiles: ImageModelProfiles,
    onSave: suspend (ImageModelProfiles, ImageModelProfiles) -> Boolean,
    onClose: () -> Unit,
) {
    val resources = LocalResources.current
    val toast = LocalLumaToast.current
    val palette = LocalLumaPalette.current
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf(profiles.entries.isEmpty()) }
    var editingIndex by remember { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun dismiss() {
        if (busy) return
        if (editing && profiles.entries.isNotEmpty()) editing = false else onClose()
    }

    fun persist(next: ImageModelProfiles) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                if (onSave(profiles, next)) {
                    editingIndex = null
                    editing = next.entries.isEmpty()
                    toast.show(resources.getString(R.string.profile_model_saved))
                } else {
                    toast.show(resources.getString(R.string.profile_model_save_failed))
                }
            } finally {
                busy = false
            }
        }
    }

    Dialog(
        onDismissRequest = ::dismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            Modifier.fillMaxSize()
                .background(Brush.verticalGradient(listOf(LabInk, palette.nightMid, Color(0xFF0A1820))))
                .drawBehind {
                    // 绘制 24dp 间距的工程蓝图网格线与右上角薄荷色光晕
                    val step = 24.dp.toPx()
                    var x = 0f
                    while (x < size.width) {
                        drawLine(Color.White.copy(alpha = 0.04f), Offset(x, 0f), Offset(x, size.height))
                        x += step
                    }
                    var y = 0f
                    while (y < size.height) {
                        drawLine(Color.White.copy(alpha = 0.04f), Offset(0f, y), Offset(size.width, y))
                        y += step
                    }
                    drawCircle(
                        Brush.radialGradient(listOf(LabMint.copy(alpha = 0.18f), Color.Transparent), Offset(size.width * 0.9f, size.height * 0.08f), size.width * 0.7f),
                        size.width * 0.7f, Offset(size.width * 0.9f, size.height * 0.08f),
                    )
                }
                .systemBarsPadding()
                .imePadding(),
        ) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Sparkle(LabMint, Modifier.size(14.dp))
                    Text(
                        stringResource(R.string.profile_lab_overline),
                        style = LumaType.Tiny.copy(fontWeight = FontWeight.Bold, letterSpacing = 2.4.sp, fontFamily = FontFamily.Monospace),
                        color = LabMint,
                        modifier = Modifier.padding(start = 8.dp).weight(1f),
                    )
                    val close = stringResource(R.string.profile_lab_close)
                    Box(
                        Modifier.size(36.dp).clip(LumaShapes.Circle).background(Color.White.copy(alpha = 0.08f))
                            .clickable(role = Role.Button, onClickLabel = close, onClick = { if (!busy) onClose() }),
                        contentAlignment = Alignment.Center,
                    ) { LumaIconGlyph(LumaIcon.Close, Color.White, size = 16.dp) }
                }
                Text(
                    stringResource(R.string.profile_lab_title),
                    style = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Black, fontSize = 32.sp),
                    color = Color.White,
                )
                if (editing) {
                    val index = editingIndex
                    key(index) {
                        EndpointEditor(
                            initial = index?.let(profiles.entries::getOrNull),
                            busy = busy,
                            onCancel = ::dismiss,
                            onSave = { persist(profiles.save(index, it)) },
                            onDelete = { if (index != null) persist(profiles.remove(index)) },
                        )
                    }
                } else {
                    Text(
                        stringResource(R.string.profile_lab_switch_hint),
                        style = LumaType.Caption,
                        color = Color.White.copy(alpha = 0.75f),
                    )
                    profiles.entries.forEachIndexed { index, endpoint ->
                        EndpointRow(
                            endpoint = endpoint,
                            active = index == profiles.selectedIndex,
                            enabled = !busy,
                            onSelect = { persist(profiles.copy(selectedIndex = index)) },
                            onEdit = {
                                editingIndex = index
                                editing = true
                            },
                        )
                    }
                    LabButton(
                        text = stringResource(R.string.profile_lab_add),
                        filled = true,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !busy,
                    ) {
                        editingIndex = null
                        editing = true
                    }
                }
            }
        }
    }
}

@Composable
private fun EndpointRow(
    endpoint: ModelEndpointSettings,
    active: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape)
            .background(if (active) LabMint.copy(alpha = 0.09f) else Color.White.copy(alpha = 0.04f))
            .border(1.dp, if (active) LabMint else Color.White.copy(alpha = 0.2f), shape)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                endpoint.label.ifBlank { endpoint.model },
                modifier = Modifier.weight(1f),
                style = LumaType.Button,
                color = Color.White,
            )
            if (active) {
                Text(stringResource(R.string.profile_lab_ready), color = LabMint, style = LumaType.Caption)
            } else {
                TextButton(enabled = enabled, onClick = onSelect) {
                    Text(stringResource(R.string.profile_lab_switch), color = LabMint)
                }
            }
        }
        Text(endpoint.baseUrl, style = LumaType.Caption, color = Color.White.copy(alpha = 0.8f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (endpoint.label.isBlank()) "" else endpoint.model,
                color = Color.White.copy(alpha = 0.65f),
                modifier = Modifier.weight(1f),
                style = LumaType.Caption,
            )
            TextButton(enabled = enabled, onClick = onEdit) {
                Text(stringResource(R.string.profile_lab_edit), color = Color.White)
            }
        }
    }
}

@Composable
private fun EndpointEditor(
    initial: ModelEndpointSettings?,
    busy: Boolean,
    onCancel: () -> Unit,
    onSave: (ModelEndpointSettings) -> Unit,
    onDelete: () -> Unit,
) {
    var baseUrl by remember { mutableStateOf(initial?.baseUrl.orEmpty()) }
    var apiKey by remember { mutableStateOf(initial?.apiKey.orEmpty()) }
    var model by remember { mutableStateOf(initial?.model.orEmpty()) }
    var label by remember { mutableStateOf(initial?.label.orEmpty()) }
    var showKey by remember { mutableStateOf(false) }
    var invalid by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    Text(
        stringResource(
            if (baseUrl.trimStart().startsWith("http://", ignoreCase = true)) {
                R.string.profile_lab_http_hint
            } else {
                R.string.profile_lab_hint
            },
        ),
        style = LumaType.Caption.copy(lineHeight = 18.sp),
        color = Color.White.copy(alpha = 0.6f),
    )
    Spacer(Modifier.height(4.dp))
    LabField(
        value = baseUrl,
        onValueChange = { baseUrl = it; invalid = false },
        label = stringResource(R.string.profile_model_base_url),
        placeholder = stringResource(R.string.profile_model_base_url_hint),
        keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
    )
    LabField(
        value = apiKey,
        onValueChange = { apiKey = it; invalid = false },
        label = stringResource(R.string.profile_model_api_key),
        keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
        hidden = !showKey,
        trailing = {
            Text(
                stringResource(if (showKey) R.string.profile_lab_hide_key else R.string.profile_lab_show_key),
                style = LumaType.Tiny,
                color = LabMint,
                modifier = Modifier.clip(LumaShapes.Pill).clickable { showKey = !showKey }.padding(horizontal = 10.dp, vertical = 6.dp),
            )
        },
    )
    LabField(
        value = model,
        onValueChange = { model = it; invalid = false },
        label = stringResource(R.string.profile_model_name),
        keyboard = KeyboardOptions(imeAction = ImeAction.Next),
    )
    if (invalid) {
        Text(stringResource(R.string.profile_model_invalid), style = LumaType.Caption, color = LumaColors.ErrorCoral)
    }
    LabField(
        value = label,
        onValueChange = { label = it },
        label = stringResource(R.string.profile_lab_label),
        keyboard = KeyboardOptions(imeAction = ImeAction.Done),
    )
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        LabButton(
            text = stringResource(R.string.profile_lab_cancel),
            filled = false,
            modifier = Modifier.weight(1f),
            enabled = !busy,
            onClick = onCancel,
        )
        LabButton(
            text = stringResource(R.string.profile_lab_save),
            filled = true,
            modifier = Modifier.weight(2f),
            enabled = !busy,
        ) {
            val next = ModelEndpointSettings(baseUrl, apiKey, model, label).normalized()
            invalid = !next.isConfigured
            if (!invalid) onSave(next)
        }
    }
    if (initial != null) {
        TextButton(onClick = { confirmDelete = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.profile_lab_delete), color = LumaColors.ErrorCoral)
        }
        if (confirmDelete) {
            AlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text(stringResource(R.string.profile_lab_delete)) },
                text = { Text(stringResource(R.string.profile_lab_delete_confirm, initial.baseUrl)) },
                confirmButton = {
                    TextButton(onClick = {
                        confirmDelete = false
                        onDelete()
                    }) { Text(stringResource(R.string.profile_lab_delete), color = LumaColors.ErrorCoral) }
                },
                dismissButton = {
                    TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.profile_lab_cancel)) }
                },
            )
        }
    }
}

/** 蓝图风格等宽字体输入框，支持密码遮罩与尾部操作槽。 */
@Composable
private fun LabField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    keyboard: KeyboardOptions,
    placeholder: String? = null,
    hidden: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 14.sp),
        visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = keyboard,
        trailingIcon = trailing,
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            cursorColor = LabMint,
            focusedBorderColor = LabMint,
            unfocusedBorderColor = Color.White.copy(alpha = 0.22f),
            focusedLabelColor = LabMint,
            unfocusedLabelColor = Color.White.copy(alpha = 0.55f),
            focusedPlaceholderColor = Color.White.copy(alpha = 0.3f),
            unfocusedPlaceholderColor = Color.White.copy(alpha = 0.3f),
            focusedContainerColor = Color.White.copy(alpha = 0.04f),
            unfocusedContainerColor = Color.White.copy(alpha = 0.04f),
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** 蓝图弹窗底部胶囊按钮（实心渐变填充或线框描边）。 */
@Composable
private fun LabButton(text: String, filled: Boolean, modifier: Modifier, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier.height(48.dp).clip(LumaShapes.Pill)
            .then(
                if (filled) Modifier.background(Brush.horizontalGradient(listOf(LabMint, Color(0xFF3FB59B))))
                else Modifier.border(1.dp, Color.White.copy(alpha = 0.3f), LumaShapes.Pill),
            )
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = LumaType.Button, color = if (filled) LabInk else Color.White, modifier = Modifier.alpha(0.95f))
    }
}
