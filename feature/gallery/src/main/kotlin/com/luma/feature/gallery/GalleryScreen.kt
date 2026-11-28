package com.luma.feature.gallery

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.luma.core.data.di.LumaGraph
import com.luma.core.designsystem.EmptyHint
import com.luma.core.designsystem.LightGallerySurface
import com.luma.core.designsystem.LocalLumaToast
import com.luma.core.designsystem.LocalMedia
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconButton
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.designsystem.SectionTitle
import com.luma.core.designsystem.StatusDot
import com.luma.core.model.media.MediaAsset
import com.luma.core.model.work.WorkKind
import com.luma.core.model.work.WorkStatus
import com.luma.core.model.work.WorkWithAssets
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.luma.core.common.LumaResult
import com.luma.core.ui.localizedText
import com.luma.core.ui.localizedTitle
import com.luma.core.ui.storedErrorText
import com.luma.core.ui.R as UiR

/** Gallery home: recent originals, works, make entries. All navigation is delegated to :app. */
@Composable
fun GalleryScreen(
    graph: LumaGraph,
    onBack: () -> Unit,
    onOpenOriginal: (Long) -> Unit,
    onOpenWork: (Long) -> Unit,
    onOpenSplitter: () -> Unit,
    onOpenGif: () -> Unit,
    onOpenVideo: () -> Unit,
    onCreateCamera: () -> Unit,
) {
    val vm: GalleryViewModel = viewModel(factory = GalleryViewModel.Factory(graph))
    val toast = LocalLumaToast.current
    val ctx = LocalContext.current
    val originals by vm.originals.collectAsState()
    val works by vm.works.collectAsState()
    val cameras by vm.cameras.collectAsState()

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

    LightGallerySurface {
        LazyVerticalGrid(
            columns = GridCells.Fixed(6),
            modifier = Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(span = { GridItemSpan(6) }) {
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    LumaIconButton(LumaIcon.Back, stringResource(UiR.string.action_back), onBack, background = LumaColors.SurfaceLight, tint = LumaColors.InkLight)
                    Text("  " + stringResource(R.string.gallery_title), style = LumaType.PageTitle, color = LumaColors.InkLight, modifier = Modifier.weight(1f))
                    LumaIconButton(LumaIcon.Add, stringResource(R.string.gallery_import), {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                    }, background = LumaColors.SurfaceLight, tint = LumaColors.InkLight)
                }
            }
            item(span = { GridItemSpan(6) }) { SectionTitle(stringResource(R.string.gallery_section_make)) }
            item(span = { GridItemSpan(6) }) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MakeEntry(stringResource(R.string.gallery_make_split), onOpenSplitter, Modifier.weight(1f))
                    MakeEntry(stringResource(R.string.gallery_make_gif), onOpenGif, Modifier.weight(1f))
                    MakeEntry(stringResource(R.string.gallery_make_frames), onOpenVideo, Modifier.weight(1f))
                    MakeEntry(stringResource(R.string.gallery_make_camera), onCreateCamera, Modifier.weight(1f))
                }
            }
            item(span = { GridItemSpan(6) }) { SectionTitle(stringResource(R.string.gallery_section_recent)) }
            if (originals.isEmpty()) {
                item(span = { GridItemSpan(6) }) { EmptyHint(stringResource(R.string.gallery_empty_recent)) }
            }
            items(originals, key = { "o${it.asset.id}" }, span = { GridItemSpan(2) }) { o ->
                Box(
                    Modifier.aspectRatio(1f).clip(LumaShapes.Tile).background(LumaColors.LineLight).clickable { onOpenOriginal(o.asset.id) },
                ) {
                    LocalMedia(graph.store.resolve(o.asset.thumbnailPath ?: o.asset.storagePath), Modifier.fillMaxSize())
                    if (o.workCount > 0) {
                        Text(
                            "${o.workCount}", style = LumaType.Tiny, color = Color.White,
                            modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).background(LumaColors.AccentBlue, LumaShapes.Pill).padding(horizontal = 6.dp),
                        )
                    }
                }
            }
            item(span = { GridItemSpan(6) }) { SectionTitle(stringResource(R.string.gallery_section_works)) }
            if (works.isEmpty()) {
                item(span = { GridItemSpan(6) }) { EmptyHint(stringResource(R.string.gallery_empty_works)) }
            }
            items(works, key = { "w${it.work.id}" }, span = { GridItemSpan(3) }) { w ->
                WorkCard(graph, w, w.localizedTitle(cameras), onClick = { onOpenWork(w.work.id) }, onRetry = { vm.retry(w.work.id) }, onDelete = { vm.deleteWork(w.work.id) })
            }
            item(span = { GridItemSpan(6) }) { Box(Modifier.height(32.dp)) }
        }
    }
}

@Composable
private fun MakeEntry(label: String, onClick: () -> Unit, modifier: Modifier) {
    Box(
        modifier.height(64.dp).clip(LumaShapes.Make).background(LumaColors.SurfaceLight).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = LumaType.Button, color = LumaColors.InkLight) }
}

@Composable
private fun WorkCard(graph: LumaGraph, w: WorkWithAssets, title: String, onClick: () -> Unit, onRetry: () -> Unit, onDelete: () -> Unit) {
    val cover: MediaAsset? = w.outputs.firstOrNull() ?: w.inputs.firstOrNull()
    Column(
        Modifier.clip(LumaShapes.WorkCard).background(LumaColors.SurfaceLight).clickable(enabled = w.work.status != WorkStatus.PROCESSING, onClick = onClick).padding(8.dp),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(LumaShapes.WorkCover).background(LumaColors.LineLight)) {
            if (cover != null) LocalMedia(graph.store.resolve(if (w.work.kind == WorkKind.VIDEO) cover.thumbnailPath ?: cover.storagePath else cover.storagePath), Modifier.fillMaxSize())
            when (w.work.status) {
                WorkStatus.PROCESSING, WorkStatus.DRAFT -> Box(Modifier.fillMaxSize().background(Color(0x66000000)), contentAlignment = Alignment.Center) {
                    Text(stringResource(UiR.string.status_processing), style = LumaType.Button, color = Color.White)
                }
                WorkStatus.FAILED -> Column(
                    Modifier.fillMaxSize().background(Color(0x99000000)).padding(8.dp),
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(storedErrorText(w.work.errorMessage), style = LumaType.Caption, color = Color.White, textAlign = TextAlign.Center)
                    Text(stringResource(UiR.string.action_retry), style = LumaType.Button, color = Color.White,
                        modifier = Modifier.padding(top = 8.dp).background(LumaColors.AccentBlue, LumaShapes.Pill).clickable(onClick = onRetry).padding(horizontal = 16.dp, vertical = 6.dp))
                }
                WorkStatus.COMPLETED -> Unit
            }
            if (w.isUnseen) StatusDot(false, Modifier.align(Alignment.TopEnd).padding(6.dp))
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = LumaType.Caption, color = LumaColors.InkLight, modifier = Modifier.weight(1f), maxLines = 1)
            Text(stringResource(UiR.string.action_delete), style = LumaType.Tiny, color = LumaColors.MuteLight, modifier = Modifier.clickable(onClick = onDelete).padding(4.dp))
        }
    }
}
