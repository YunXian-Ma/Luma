package com.luma.feature.gallery.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaType
import com.luma.core.model.album.Album
import com.luma.core.ui.localizedName
import com.luma.feature.gallery.R
import com.luma.core.ui.R as UiR

/** Long-press menu of a set card: file it into a user album, take it out of the current one, delete it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SetActionsSheet(
    userAlbums: List<Album>,
    currentAlbum: Album?,
    onAddTo: (Album) -> Unit,
    onNewAlbum: () -> Unit,
    onRemoveFromCurrent: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color.White) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
            Text(stringResource(R.string.set_add_to_album), style = LumaType.Section, color = LumaColors.InkLight, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            userAlbums.filter { it.id != currentAlbum?.id }.forEach { a -> Row(a.localizedName()) { onAddTo(a) } }
            Row("＋ " + stringResource(R.string.set_new_album), onClick = onNewAlbum)
            if (currentAlbum != null) Row(stringResource(R.string.set_remove_from_album), onClick = onRemoveFromCurrent)
            Row(stringResource(R.string.set_delete), color = LumaColors.ErrorCoral, onClick = onDelete)
        }
    }
}

@Composable
private fun Row(label: String, color: Color = LumaColors.InkLight, onClick: () -> Unit) {
    Text(label, style = LumaType.Button, color = color, modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp))
}

@Composable
internal fun DeleteSetDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.set_delete_title)) },
        text = { Text(stringResource(R.string.set_delete_body)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(UiR.string.action_delete), color = LumaColors.ErrorCoral) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.action_cancel)) } },
    )
}
