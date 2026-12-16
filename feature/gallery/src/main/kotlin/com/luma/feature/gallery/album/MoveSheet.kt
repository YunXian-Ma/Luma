package com.luma.feature.gallery.album

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LumaType
import com.luma.core.model.album.AlbumRef
import com.luma.core.model.album.AlbumSummary
import com.luma.core.ui.localizedName
import com.luma.feature.gallery.R

/** 移动照片集的底部弹窗：支持移出当前相册、移入已有用户相册，或新建相册并移入。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MoveSheet(
    albums: List<AlbumSummary>,
    currentAlbumId: Long?,
    canRemove: Boolean,
    onMoveTo: (Long) -> Unit,
    onRemove: () -> Unit,
    onNewAlbum: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalLumaPalette.current
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = palette.card) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
            Text(
                stringResource(R.string.album_move_title),
                style = LumaType.Section,
                color = palette.ink,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            if (canRemove) SheetRow(stringResource(R.string.album_move_out), palette.ink, true, onRemove)
            albums.forEach { a ->
                val id = (a.ref as? AlbumRef.User)?.id ?: return@forEach
                val here = id == currentAlbumId
                SheetRow(a.localizedName(), if (here) palette.mute else palette.ink, !here) { onMoveTo(id) }
            }
            SheetRow(stringResource(R.string.album_move_new), palette.accent, true, onNewAlbum)
        }
    }
}

/** 底部弹窗中的单行选项。 */
@Composable
private fun SheetRow(label: String, color: Color, enabled: Boolean, onClick: () -> Unit) {
    Text(
        label,
        style = LumaType.Button,
        color = color,
        modifier = Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp),
    )
}
