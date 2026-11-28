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

/** Top-right share button: save to the system gallery or hand off to another app. */
@Composable
internal fun ShareMenu(onSave: () -> Unit, onShare: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        LumaIconButton(LumaIcon.Share, stringResource(R.string.set_share), { open = true })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.set_share_save)) }, onClick = { open = false; onSave() })
            DropdownMenuItem(text = { Text(stringResource(R.string.set_share_to)) }, onClick = { open = false; onShare() })
        }
    }
}
