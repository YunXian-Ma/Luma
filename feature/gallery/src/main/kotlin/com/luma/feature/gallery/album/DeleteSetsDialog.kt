package com.luma.feature.gallery.album

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.luma.core.designsystem.LumaColors
import com.luma.feature.gallery.R
import com.luma.core.ui.R as UiR

/** 批量删除照片集前的二次确认弹窗，提示待删除数量与不可恢复影响。 */
@Composable
internal fun ConfirmDeleteSetsDialog(count: Int, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val resources = LocalContext.current.resources
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(resources.getQuantityString(R.plurals.sets_delete_title, count, count)) },
        text = { Text(stringResource(R.string.sets_delete_body)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(UiR.string.action_delete), color = LumaColors.ErrorCoral) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.action_cancel)) } },
    )
}
