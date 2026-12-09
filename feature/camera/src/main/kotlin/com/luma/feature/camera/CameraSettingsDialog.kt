package com.luma.feature.camera

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.luma.core.designsystem.LumaType
import com.luma.core.model.camera.CapturePreferences
import com.luma.core.model.camera.CaptureTimer
import com.luma.core.model.camera.PhotoFraming

/**
 * 相机设置弹窗：用于配置画幅比例、九宫格辅助线、水平仪开关及定时倒计时。
 */
@Composable
fun CameraSettingsDialog(
    preferences: CapturePreferences,
    onUpdate: ((CapturePreferences) -> CapturePreferences) -> Unit,
    onClose: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.camera_settings_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.camera_settings_ratio), style = LumaType.Section)
                Column(Modifier.selectableGroup()) {
                    PhotoFraming.entries.forEach { ratio ->
                        val label = when (ratio) {
                            PhotoFraming.FULL -> R.string.camera_ratio_full
                            PhotoFraming.THREE_FOUR -> R.string.camera_ratio_three_four
                            PhotoFraming.SQUARE -> R.string.camera_ratio_square
                            PhotoFraming.NINE_SIXTEEN -> R.string.camera_ratio_nine_sixteen
                        }
                        CameraSettingChoice(stringResource(label), preferences.framing == ratio) {
                            onUpdate { it.copy(framing = ratio) }
                        }
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                CameraSettingToggle(stringResource(R.string.camera_settings_grid), preferences.grid) { enabled ->
                    onUpdate { it.copy(grid = enabled) }
                }
                CameraSettingToggle(stringResource(R.string.camera_settings_level), preferences.level) { enabled ->
                    onUpdate { it.copy(level = enabled) }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text(stringResource(R.string.camera_settings_timer), style = LumaType.Section)
                Column(Modifier.selectableGroup()) {
                    CaptureTimer.entries.forEach { timer ->
                        val label = if (timer == CaptureTimer.OFF) stringResource(R.string.camera_timer_off)
                        else stringResource(R.string.camera_timer_seconds, timer.seconds)
                        CameraSettingChoice(label, preferences.timer == timer) { onUpdate { it.copy(timer = timer) } }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.camera_settings_done)) } },
    )
}

/** 单选设置项行（画幅比例或定时秒数）。 */
@Composable
private fun CameraSettingChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onClick).padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, style = LumaType.Button)
    }
}

/** 开关设置项行（九宫格、水平仪）。 */
@Composable
private fun CameraSettingToggle(label: String, enabled: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(enabled, role = Role.Switch, onValueChange = onToggle).padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = LumaType.Button, modifier = Modifier.weight(1f))
        Switch(checked = enabled, onCheckedChange = null)
    }
}
