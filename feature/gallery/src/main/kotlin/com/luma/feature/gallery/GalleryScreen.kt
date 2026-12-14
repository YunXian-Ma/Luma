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
import androidx.compose.ui.platform.LocalResources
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
import com.luma.core.designsystem.LocalBottomBarInset
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconButton
import com.luma.core.model.album.AlbumRef
import com.luma.core.ui.localizedText
import com.luma.feature.gallery.home.AlbumCard
import com.luma.feature.gallery.home.AlbumNameDialog
import com.luma.feature.gallery.home.NewAlbumCard

/** 相册命名弹窗的请求类型：新建相册或重命名/删除已有用户相册。 */
private sealed interface AlbumNameRequest {
    data object Create : AlbumNameRequest
    data class Rename(val id: Long, val name: String) : AlbumNameRequest
}

/**
 * 以相册为主入口的图库首页：“全部”、“最近”及用户相册以堆叠卡片网格展示，点击进入相册，长按用户相册可重命名或删除。
 */
@Composable
fun GalleryScreen(graph: LumaGraph, onOpenAlbum: (AlbumRef) -> Unit) {
    val vm: GalleryViewModel = viewModel(factory = GalleryViewModel.Factory(graph))
    val ctx = LocalContext.current
    val resources = LocalResources.current
    val toast = LocalLumaToast.current
    val palette = LocalLumaPalette.current
    val albums by vm.albums.collectAsState()
    var nameRequest by remember { mutableStateOf<AlbumNameRequest?>(null) }

    // 注册系统照片/视频选择器，选中后立即导入到本地私有存储
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            vm.import(uri) { r ->
                toast.show(
                    when (r) {
                        is LumaResult.Ok -> resources.getString(R.string.gallery_import_done)
                        is LumaResult.Err -> resources.getString(R.string.gallery_import_failed, r.error.localizedText(ctx))
                    },
                )
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp + LocalBottomBarInset.current),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(span = { GridItemSpan(2) }) {
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.gallery_title),
                        style = TextStyle(color = palette.ink, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold),
                        modifier = Modifier.weight(1f),
                    )
                    LumaIconButton(
                        LumaIcon.Add, stringResource(R.string.gallery_import),
                        { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
                        modifier = Modifier.size(36.dp), background = palette.glass, tint = palette.ink,
                    )
                }
            }
            itemsIndexed(albums.orEmpty(), key = { _, a -> a.ref.routeArg() }) { _, a ->
                // 仅用户自建相册支持长按重命名或删除，“全部”与“最近”为系统内置相册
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
