package com.luma.feature.gallery

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import com.luma.core.designsystem.LocalLumaToast
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconButton
import com.luma.core.designsystem.LumaType
import com.luma.core.designsystem.Sticker
import com.luma.core.designsystem.StickerImage
import com.luma.core.model.album.Album
import com.luma.core.model.photoset.PhotoSetSummary
import com.luma.core.ui.localizedName
import com.luma.core.ui.localizedText
import com.luma.feature.gallery.home.AlbumNameDialog
import com.luma.feature.gallery.home.AlbumRow
import com.luma.feature.gallery.home.DeleteSetDialog
import com.luma.feature.gallery.home.PhotoSetCard
import com.luma.feature.gallery.home.SetActionsSheet
import com.luma.core.ui.R as UiR

private sealed interface AlbumNameRequest {
    data class Create(val addSetId: Long?) : AlbumNameRequest
    data class Rename(val album: Album) : AlbumNameRequest
}

/** Photo sets as stacked cards, filtered by the album row. Tap a card to open the set. */
@Composable
fun GalleryScreen(graph: LumaGraph, onBack: () -> Unit, onOpenSet: (Long) -> Unit) {
    val vm: GalleryViewModel = viewModel(factory = GalleryViewModel.Factory(graph))
    val ctx = LocalContext.current
    val toast = LocalLumaToast.current
    val albums by vm.albums.collectAsState()
    val albumId by vm.albumId.collectAsState()
    val sets by vm.sets.collectAsState()
    val cameras by vm.cameras.collectAsState()
    var menuFor by remember { mutableStateOf<PhotoSetSummary?>(null) }
    var confirmDelete by remember { mutableStateOf<Long?>(null) }
    var nameRequest by remember { mutableStateOf<AlbumNameRequest?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            vm.import(uri) { r ->
                toast.show(
                    when (r) {
                        is LumaResult.Ok -> ctx.getString(R.string.gallery_import_done)
                        is LumaResult.Err -> ctx.getString(R.string.gallery_import_failed, r.error.localizedText(ctx))
                    },
                )
            }
        }
    }

    Box(
        Modifier.fillMaxSize().background(LumaColors.GalleryPaper).drawBehind {
            drawRect(
                Brush.radialGradient(
                    LumaColors.PopGradient.map { it.copy(alpha = 0.35f) } + LumaColors.GalleryPaper.copy(alpha = 0f),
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
                    LumaIconButton(LumaIcon.Back, stringResource(UiR.string.action_back), onBack, background = LumaColors.SurfaceLight, tint = LumaColors.InkLight)
                    Text(
                        stringResource(R.string.gallery_title),
                        style = TextStyle(brush = Brush.linearGradient(listOf(LumaColors.PopViolet, LumaColors.PopMagenta, LumaColors.PopOrange)), fontSize = 28.sp, fontWeight = FontWeight.Black),
                        modifier = Modifier.weight(1f).padding(start = 12.dp),
                    )
                    LumaIconButton(
                        LumaIcon.Add, stringResource(R.string.gallery_import),
                        { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
                        background = LumaColors.SurfaceLight, tint = LumaColors.InkLight,
                    )
                }
            }
            item(span = { GridItemSpan(2) }) {
                AlbumRow(
                    albums = albums,
                    selectedId = albumId,
                    onSelect = vm::selectAlbum,
                    onCreate = { nameRequest = AlbumNameRequest.Create(addSetId = null) },
                    onEdit = { nameRequest = AlbumNameRequest.Rename(it) },
                )
            }
            val list = sets
            if (list != null && list.isEmpty()) {
                item(span = { GridItemSpan(2) }) {
                    Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        StickerImage(Sticker.BadgeNew, Modifier.size(140.dp))
                        Text(stringResource(R.string.gallery_empty), style = LumaType.Body, color = LumaColors.MuteLight, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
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
                        onLongClick = { menuFor = s },
                    )
                }
            }
        }
    }

    menuFor?.let { s ->
        val current = albums.firstOrNull { it.id == albumId }
        SetActionsSheet(
            userAlbums = albums.filter { !it.isOfficial },
            currentAlbum = current,
            onAddTo = { a ->
                vm.addToAlbum(a.id, s.set.id)
                menuFor = null
                toast.show(ctx.getString(R.string.set_added_to_album, a.name.orEmpty()))
            },
            onNewAlbum = {
                nameRequest = AlbumNameRequest.Create(addSetId = s.set.id)
                menuFor = null
            },
            onRemoveFromCurrent = {
                current?.let { vm.removeFromAlbum(it.id, s.set.id) }
                menuFor = null
            },
            onDelete = {
                confirmDelete = s.set.id
                menuFor = null
            },
            onDismiss = { menuFor = null },
        )
    }

    confirmDelete?.let { id ->
        DeleteSetDialog(
            onConfirm = {
                vm.deleteSet(id)
                confirmDelete = null
            },
            onDismiss = { confirmDelete = null },
        )
    }

    when (val req = nameRequest) {
        is AlbumNameRequest.Create -> AlbumNameDialog(
            title = stringResource(R.string.album_create_title),
            initial = "",
            onConfirm = { name ->
                vm.createAlbum(name, req.addSetId) { r ->
                    when (r) {
                        is LumaResult.Ok -> nameRequest = null
                        is LumaResult.Err -> toast.show(r.error.localizedText(ctx))
                    }
                }
            },
            onDismiss = { nameRequest = null },
        )
        is AlbumNameRequest.Rename -> AlbumNameDialog(
            title = stringResource(R.string.album_rename_title),
            initial = req.album.localizedName(),
            onConfirm = { name ->
                vm.renameAlbum(req.album.id, name) { r ->
                    when (r) {
                        is LumaResult.Ok -> nameRequest = null
                        is LumaResult.Err -> toast.show(r.error.localizedText(ctx))
                    }
                }
            },
            onDismiss = { nameRequest = null },
            onDelete = {
                vm.deleteAlbum(req.album.id)
                nameRequest = null
            },
        )
        null -> Unit
    }
}
