package com.luma.feature.camera.capture

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.luma.feature.camera.R

/**
 * 远程 AI 相机隐私授权确认弹窗：首次使用需要云端模型处理的相机前向用户征求同意。
 */
@Composable
internal fun RemoteAiConsentDialog(
    onAccept: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.camera_remote_consent_title)) },
        text = { Text(stringResource(R.string.camera_remote_consent_message)) },
        confirmButton = {
            TextButton(onClick = onAccept) {
                Text(stringResource(R.string.camera_remote_consent_accept))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.camera_remote_consent_cancel))
            }
        },
    )
}
