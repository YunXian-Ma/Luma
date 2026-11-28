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
    val originals by vm.originals.collectAsState()
    val works by vm.works.collectAsState()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.import(uri) { toast.show(it) }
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
                    LumaIconButton(LumaIcon.Back, "返回", onBack, background = LumaColors.SurfaceLight, tint = LumaColors.InkLight)
                    Text("  图库", style = LumaType.PageTitle, color = LumaColors.InkLight, modifier = Modifier.weight(1f))
                    LumaIconButton(LumaIcon.Add, "导入", {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                    }, background = LumaColors.SurfaceLight, tint = LumaColors.InkLight)
                }
            }
            item(span = { GridItemSpan(6) }) { SectionTitle("制作") }
            item(span = { GridItemSpan(6) }) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MakeEntry("切图", onOpenSplitter, Modifier.weight(1f))
                    MakeEntry("GIF", onOpenGif, Modifier.weight(1f))
                    MakeEntry("抽帧", onOpenVideo, Modifier.weight(1f))
                    MakeEntry("相机", onCreateCamera, Modifier.weight(1f))
                }
            }
            item(span = { GridItemSpan(6) }) { SectionTitle("最近原图") }
            if (originals.isEmpty()) {
                item(span = { GridItemSpan(6) }) { EmptyHint("还没有照片，去拍一张或导入") }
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
            item(span = { GridItemSpan(6) }) { SectionTitle("作品") }
            if (works.isEmpty()) {
                item(span = { GridItemSpan(6) }) { EmptyHint("作品会出现在这里") }
            }
            items(works, key = { "w${it.work.id}" }, span = { GridItemSpan(3) }) { w ->
                WorkCard(graph, w, onClick = { onOpenWork(w.work.id) }, onRetry = { vm.retry(w.work.id) }, onDelete = { vm.deleteWork(w.work.id) })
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
private fun WorkCard(graph: LumaGraph, w: WorkWithAssets, onClick: () -> Unit, onRetry: () -> Unit, onDelete: () -> Unit) {
    val cover: MediaAsset? = w.outputs.firstOrNull() ?: w.inputs.firstOrNull()
    Column(
        Modifier.clip(LumaShapes.WorkCard).background(LumaColors.SurfaceLight).clickable(enabled = w.work.status != WorkStatus.PROCESSING, onClick = onClick).padding(8.dp),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(LumaShapes.WorkCover).background(LumaColors.LineLight)) {
            if (cover != null) LocalMedia(graph.store.resolve(if (w.work.kind == WorkKind.VIDEO) cover.thumbnailPath ?: cover.storagePath else cover.storagePath), Modifier.fillMaxSize())
            when (w.work.status) {
                WorkStatus.PROCESSING, WorkStatus.DRAFT -> Box(Modifier.fillMaxSize().background(Color(0x66000000)), contentAlignment = Alignment.Center) {
                    Text("处理中…", style = LumaType.Button, color = Color.White)
                }
                WorkStatus.FAILED -> Column(
                    Modifier.fillMaxSize().background(Color(0x99000000)).padding(8.dp),
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(w.work.errorMessage ?: "处理失败", style = LumaType.Caption, color = Color.White, textAlign = TextAlign.Center)
                    Text("重试", style = LumaType.Button, color = Color.White,
                        modifier = Modifier.padding(top = 8.dp).background(LumaColors.AccentBlue, LumaShapes.Pill).clickable(onClick = onRetry).padding(horizontal = 16.dp, vertical = 6.dp))
                }
                WorkStatus.COMPLETED -> Unit
            }
            if (w.isUnseen) StatusDot(false, Modifier.align(Alignment.TopEnd).padding(6.dp))
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(w.displayName, style = LumaType.Caption, color = LumaColors.InkLight, modifier = Modifier.weight(1f), maxLines = 1)
            Text("删除", style = LumaType.Tiny, color = LumaColors.MuteLight, modifier = Modifier.clickable(onClick = onDelete).padding(4.dp))
        }
    }
}
