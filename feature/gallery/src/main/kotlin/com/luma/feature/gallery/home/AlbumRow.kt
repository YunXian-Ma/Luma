package com.luma.feature.gallery.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.designsystem.Sticker
import com.luma.core.designsystem.StickerImage
import com.luma.core.model.album.Album
import com.luma.core.ui.localizedName
import com.luma.core.ui.sticker
import com.luma.core.ui.R as UiR

/** All · non-empty official albums · user albums · "+". Long-press a user album to rename/delete it. */
@Composable
internal fun AlbumRow(
    albums: List<Album>,
    selectedId: Long?,
    onSelect: (Long?) -> Unit,
    onCreate: () -> Unit,
    onEdit: (Album) -> Unit,
) {
    val visible = albums.filter { !it.isOfficial || it.setCount > 0 || it.id == selectedId }
    LazyRow(contentPadding = PaddingValues(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item(key = "all") { AlbumChip(Sticker.AlbumAll, stringResource(UiR.string.album_all), selectedId == null, onClick = { onSelect(null) }) }
        items(visible, key = { it.id }) { a ->
            AlbumChip(a.sticker(), a.localizedName(), a.id == selectedId, onClick = { onSelect(a.id) }, onLongClick = if (a.isOfficial) null else ({ onEdit(a) }))
        }
        item(key = "new") { AlbumChip(Sticker.AlbumNew, stringResource(UiR.string.album_new), false, onClick = onCreate) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumChip(sticker: Sticker?, label: String, selected: Boolean, onClick: () -> Unit, onLongClick: (() -> Unit)? = null) {
    val scale by animateFloatAsState(if (selected) 1.1f else 1f, label = "albumChip")
    Column(
        Modifier.width(64.dp).combinedClickable(onClick = onClick, onLongClick = onLongClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(58.dp, 52.dp).graphicsLayer {
                scaleX = scale
                scaleY = scale
                rotationZ = if (selected) -6f else 0f
            },
            contentAlignment = Alignment.Center,
        ) {
            if (sticker != null) StickerImage(sticker, Modifier.fillMaxSize()) else Initial(label)
        }
        Text(
            label,
            style = LumaType.Tiny.copy(fontWeight = FontWeight.ExtraBold),
            color = if (selected) Color.White else Color(0xFF3B2A66),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = (if (selected) Modifier.background(LumaColors.InkLight, LumaShapes.Pill) else Modifier).padding(horizontal = 6.dp, vertical = 1.dp),
        )
    }
}

@Composable
private fun Initial(label: String) {
    Box(
        Modifier.size(46.dp).background(Brush.linearGradient(LumaColors.PopGradient), CircleShape).border(3.dp, Color.White, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(label.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Black, fontSize = 20.sp)
    }
}
