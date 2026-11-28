package com.luma.feature.gallery.album

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.luma.core.common.LumaResult
import com.luma.core.data.di.LumaGraph
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LocalLumaToast
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconButton
import com.luma.core.designsystem.LumaType
import com.luma.core.designsystem.Sticker
import com.luma.core.designsystem.StickerImage
import com.luma.core.model.album.AlbumRef
import com.luma.core.ui.localizedName
import com.luma.core.ui.localizedText
import com.luma.feature.gallery.R
import com.luma.feature.gallery.home.AlbumNameDialog
import com.luma.feature.gallery.home.PhotoSetCard
import com.luma.core.ui.R as UiR

/** The photo sets of one album (or All / Recent) as stacked cards. */
@Composable
fun AlbumScreen(graph: LumaGraph, ref: AlbumRef, onBack: () -> Unit, onOpenSet: (Long) -> Unit) {
    val vm: AlbumViewModel = viewModel(key = "album-${ref.routeArg()}", factory = AlbumViewModel.Factory(graph, ref))
    val ctx = LocalContext.current
    val toast = LocalLumaToast.current
    val palette = LocalLumaPalette.current
    val sets by vm.sets.collectAsState()
    val cameras by vm.cameras.collectAsState()
    val album by vm.album.collectAsState()
    val albumGone by vm.albumGone.collectAsState()
    var showRename by remember { mutableStateOf(false) }

    // Leave once, whether the album vanished or the user deleted it from the dialog.
    var closed by remember { mutableStateOf(false) }
    val close: () -> Unit = {
        if (!closed) {
            closed = true
            onBack()
        }
    }
    LaunchedEffect(albumGone) { if (albumGone) close() }

    val title = album?.localizedName().orEmpty()
    val list = sets

    Box(
        Modifier.fillMaxSize().background(palette.background).drawBehind {
            drawRect(
                Brush.radialGradient(
                    listOf(palette.backgroundTint, Color.Transparent),
                    center = Offset(size.width * 0.3f, 0f),
                    radius = size.width * 0.9f,
                ),
            )
        },
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item(span = { GridItemSpan(2) }) {
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    LumaIconButton(LumaIcon.Back, stringResource(UiR.string.action_back), close, background = palette.card, tint = palette.ink)
                    Text(
                        title,
                        style = TextStyle(color = palette.ink, fontSize = 24.sp, fontWeight = FontWeight.Black),
                        maxLines = 1,
                        modifier = Modifier.weight(1f).padding(start = 12.dp),
                    )
                    if (ref is AlbumRef.User) {
                        LumaIconButton(LumaIcon.More, stringResource(R.string.album_rename_title), { showRename = true }, background = palette.card, tint = palette.ink)
                    }
                }
            }
            if (list != null && list.isEmpty()) {
                item(span = { GridItemSpan(2) }) {
                    Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        StickerImage(Sticker.BadgeNew, Modifier.size(120.dp))
                        Text(
                            stringResource(if (ref is AlbumRef.User) R.string.album_empty_user else R.string.gallery_empty),
                            style = LumaType.Body,
                            color = palette.mute,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                    }
                }
            }
            if (list != null) {
                itemsIndexed(list, key = { _, s -> s.set.id }) { i, s ->
                    PhotoSetCard(
                        summary = s,
                        cameras = cameras,
                        resolve = graph.store::resolve,
                        swayPhase = i,
                        onClick = { onOpenSet(s.set.id) },
                        onLongClick = {},
                    )
                }
            }
        }
    }

    if (showRename) {
        AlbumNameDialog(
            title = stringResource(R.string.album_rename_title),
            initial = title,
            onConfirm = { name ->
                vm.renameAlbum(name) { r ->
                    when (r) {
                        is LumaResult.Ok -> showRename = false
                        is LumaResult.Err -> toast.show(r.error.localizedText(ctx))
                    }
                }
            },
            onDismiss = { showRename = false },
            onDelete = {
                vm.deleteAlbum { r ->
                    when (r) {
                        is LumaResult.Ok -> {
                            showRename = false
                            close()
                        }
                        is LumaResult.Err -> toast.show(r.error.localizedText(ctx))
                    }
                }
            },
        )
    }
}
