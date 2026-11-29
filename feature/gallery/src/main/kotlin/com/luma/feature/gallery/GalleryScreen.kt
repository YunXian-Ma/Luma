package com.luma.feature.gallery

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.luma.core.common.LumaResult
import com.luma.core.data.di.LumaGraph
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LocalLumaToast
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconButton
import com.luma.core.model.album.AlbumRef
import com.luma.core.ui.localizedText
import com.luma.feature.gallery.home.AlbumCard
import com.luma.feature.gallery.home.AlbumNameDialog
import com.luma.feature.gallery.home.NewAlbumCard

private sealed interface AlbumNameRequest {
    data object Create : AlbumNameRequest
    data class Rename(val id: Long, val name: String) : AlbumNameRequest
}

/** Album-first gallery: All, Recent and the user's albums as stacked cards. Tap an album to open it. */
@Composable
fun GalleryScreen(graph: LumaGraph, onBack: () -> Unit, onOpenAlbum: (AlbumRef) -> Unit) {
    val vm: GalleryViewModel = viewModel(factory = GalleryViewModel.Factory(graph))
    val ctx = LocalContext.current
    val toast = LocalLumaToast.current
    val palette = LocalLumaPalette.current
    val albums by vm.albums.collectAsState()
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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(span = { GridItemSpan(2) }) {
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    LumaIconButton(
                        LumaIcon.Back,
                        stringResource(com.luma.core.ui.R.string.action_back),
                        onBack,
                        background = palette.card,
                        tint = palette.ink,
                    )
                    Text(
                        stringResource(R.string.gallery_title),
                        style = TextStyle(color = palette.ink, fontSize = 28.sp, fontWeight = FontWeight.Black),
                        modifier = Modifier.weight(1f).padding(start = 8.dp),
                    )
                    LumaIconButton(
                        LumaIcon.Add, stringResource(R.string.gallery_import),
                        { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
                        background = palette.card, tint = palette.ink,
                    )
                }
            }
            itemsIndexed(albums.orEmpty(), key = { _, a -> a.ref.routeArg() }) { _, a ->
                val user = a.ref as? AlbumRef.User
                AlbumCard(
                    summary = a,
                    resolve = graph.store::resolve,
                    onClick = { onOpenAlbum(a.ref) },
                    onLongClick = user?.let { u -> { nameRequest = AlbumNameRequest.Rename(u.id, a.name.orEmpty()) } },
                )
            }
            item(key = "new") { NewAlbumCard { nameRequest = AlbumNameRequest.Create } }
        }
    }

    when (val req = nameRequest) {
        AlbumNameRequest.Create -> AlbumNameDialog(
            title = stringResource(R.string.album_create_title),
            initial = "",
            onConfirm = { name ->
                vm.createAlbum(name) { r ->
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
            initial = req.name,
            onConfirm = { name ->
                vm.renameAlbum(req.id, name) { r ->
                    when (r) {
                        is LumaResult.Ok -> nameRequest = null
                        is LumaResult.Err -> toast.show(r.error.localizedText(ctx))
                    }
                }
            },
            onDismiss = { nameRequest = null },
            onDelete = {
                vm.deleteAlbum(req.id) { r ->
                    when (r) {
                        is LumaResult.Ok -> nameRequest = null
                        is LumaResult.Err -> toast.show(r.error.localizedText(ctx))
                    }
                }
            },
        )
        null -> Unit
    }
}
