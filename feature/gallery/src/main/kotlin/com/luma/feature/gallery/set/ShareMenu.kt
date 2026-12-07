package com.luma.feature.gallery.set

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconButton
import com.luma.feature.gallery.R

/** Top-right photo actions button: edit, save to the system gallery, or share to another app. */
@Composable
internal fun ShareMenu(
    onSave: () -> Unit,
    onShare: () -> Unit,
    onEdit: (() -> Unit)? = null,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        LumaIconButton(LumaIcon.More, stringResource(R.string.set_actions), { open = true })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (onEdit != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.set_edit)) },
                    onClick = { open = false; onEdit() },
                )
            }
            DropdownMenuItem(text = { Text(stringResource(R.string.set_share_save)) }, onClick = { open = false; onSave() })
            DropdownMenuItem(text = { Text(stringResource(R.string.set_share_to)) }, onClick = { open = false; onShare() })
        }
    }
}
