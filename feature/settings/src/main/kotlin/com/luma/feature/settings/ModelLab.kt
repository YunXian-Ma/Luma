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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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

/**
 * 隐藏的模型实验室弹窗（连续点击版本胶囊触发）：
 * 提供全屏蓝图风格表单，用于填写图像生成服务的 Base URL、API Key 与模型名称。
 * 保存配置后会重置远程 AI 授权状态，确保下次使用时重新征求用户确认。
 */
@Composable
internal fun ModelLab(
    settings: ModelEndpointSettings,
    onSave: suspend (ModelEndpointSettings) -> Boolean,
    onClose: () -> Unit,
) {
    val resources = LocalResources.current
    val toast = LocalLumaToast.current
    val palette = LocalLumaPalette.current
    val scope = rememberCoroutineScope()
    var baseUrl by remember { mutableStateOf(settings.baseUrl) }
    var apiKey by remember { mutableStateOf(settings.apiKey) }
    var model by remember { mutableStateOf(settings.model) }
    var showKey by remember { mutableStateOf(false) }
    var invalid by remember { mutableStateOf(false) }

    // 校验并保存模型配置；允许全部留空以清除配置
    fun save(next: ModelEndpointSettings) {
        val empty = next.baseUrl.isBlank() && next.apiKey.isBlank() && next.model.isBlank()
        if (!empty && !next.isConfigured) {
            invalid = true
            return
        }
        scope.launch {
            if (onSave(next)) {
                toast.show(resources.getString(R.string.profile_model_saved))
                onClose()
            } else {
                toast.show(resources.getString(R.string.profile_model_save_failed))
            }
        }
    }

    Dialog(
        onDismissRequest = onClose,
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
                            .clickable(role = Role.Button, onClickLabel = close, onClick = onClose),
                        contentAlignment = Alignment.Center,
                    ) { LumaIconGlyph(LumaIcon.Close, Color.White, size = 16.dp) }
                }
                Text(
                    stringResource(R.string.profile_lab_title),
                    style = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Black, fontSize = 32.sp),
                    color = Color.White,
                )
                StatusPill(settings.isConfigured)
                Text(
                    stringResource(R.string.profile_lab_hint),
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
                    keyboard = KeyboardOptions(imeAction = ImeAction.Done),
                )
                if (invalid) {
                    Text(stringResource(R.string.profile_model_invalid), style = LumaType.Caption, color = LumaColors.ErrorCoral)
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LabButton(
                        text = stringResource(R.string.profile_lab_clear),
                        filled = false,
                        modifier = Modifier.weight(1f),
                    ) {
                        baseUrl = ""
                        apiKey = ""
                        model = ""
                        save(ModelEndpointSettings("", "", ""))
                    }
                    LabButton(
                        text = stringResource(R.string.profile_lab_save),
                        filled = true,
                        modifier = Modifier.weight(2f),
                    ) { save(ModelEndpointSettings(baseUrl.trim(), apiKey.trim(), model.trim())) }
                }
            }
        }
    }
}

/** 模型配置就绪状态指示胶囊。 */
@Composable
private fun StatusPill(ready: Boolean) {
    Row(
        Modifier.background(Color.White.copy(alpha = 0.08f), LumaShapes.Pill).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(7.dp).background(if (ready) LabMint else Color(0xFFF2A38F), LumaShapes.Circle))
        Text(
            stringResource(if (ready) R.string.profile_lab_ready else R.string.profile_lab_empty),
            style = LumaType.Tiny.copy(fontFamily = FontFamily.Monospace),
            color = Color.White.copy(alpha = 0.85f),
        )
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
private fun LabButton(text: String, filled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(48.dp).clip(LumaShapes.Pill)
            .then(
                if (filled) Modifier.background(Brush.horizontalGradient(listOf(LabMint, Color(0xFF3FB59B))))
                else Modifier.border(1.dp, Color.White.copy(alpha = 0.3f), LumaShapes.Pill),
            )
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = LumaType.Button, color = if (filled) LabInk else Color.White, modifier = Modifier.alpha(0.95f))
    }
}
