package com.luma.feature.gallery.album

import androidx.activity.compose.BackHandler
import com.luma.feature.gallery.ExportSheet
import com.luma.feature.gallery.launchShare
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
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
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconButton
import com.luma.core.designsystem.LumaIconGlyph
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.model.album.AlbumRef
import com.luma.core.ui.localizedName
import com.luma.core.ui.localizedText
import com.luma.feature.gallery.R
import com.luma.feature.gallery.home.AlbumNameDialog
import com.luma.feature.gallery.home.PhotoSetCardHeight
import com.luma.feature.gallery.home.PhotoSetCard
import com.luma.core.ui.R as UiR

/**
 * 单个相册（含“全部”与“最近”）的照片集网格页面。
 * 长按卡片进入多选模式，可对选中的照片集执行移动、分享或批量删除操作。
 */
@Composable
fun AlbumScreen(graph: LumaGraph, ref: AlbumRef, onBack: () -> Unit, onOpenSet: (Long) -> Unit) {
    val vm: AlbumViewModel = viewModel(key = "album-${ref.routeArg()}", factory = AlbumViewModel.Factory(graph, ref))
    val ctx = LocalContext.current
    val resources = LocalResources.current
    val toast = LocalLumaToast.current
    val palette = LocalLumaPalette.current
    val membership by vm.membership.collectAsState()
    val cards by vm.cards.collectAsState()
    val list = remember(membership) { membership?.map { it.first } }
    val grid = rememberLazyGridState()
    LaunchedEffect(grid) {
        snapshotFlow {
            val visible = grid.layoutInfo.visibleItemsInfo
            (grid.firstVisibleItemIndex - 1) to ((visible.lastOrNull()?.index ?: 1) - 1)
        }.collect { (first, last) -> vm.showRange(first, last) }
    }
    val album by vm.album.collectAsState()
    val albumGone by vm.albumGone.collectAsState()
    val userAlbums by vm.userAlbums.collectAsState()
    val selecting by vm.selecting.collectAsState()
    val selected by vm.selectedIds.collectAsState()
    var showRename by remember { mutableStateOf(false) }
    var showMove by remember { mutableStateOf(false) }
    var showNewAlbum by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    // 确保只触发一次退出回调（无论是相册被外部移除还是用户在弹窗中删除）
    var closed by remember { mutableStateOf(false) }
    val close: () -> Unit = {
        if (!closed) {
            closed = true
            onBack()
        }
    }
    LaunchedEffect(albumGone) { if (albumGone) close() }
    // 多选模式下按系统返回键优先退出多选，而不是直接离开页面
    BackHandler(enabled = selecting) { vm.clearSelection() }

    val title = album?.localizedName().orEmpty()
    val anyFiled = membership.orEmpty().any { (id, albumId) -> albumId != null && id in selected }
    val onMoved: (LumaResult<Unit>) -> Unit = { r ->
        toast.show(
            when (r) {
                is LumaResult.Ok -> resources.getString(R.string.album_moved)
                is LumaResult.Err -> r.error.localizedText(ctx)
            },
        )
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
            state = grid,
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = if (selecting) 104.dp else 32.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item(span = { GridItemSpan(2) }) {
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (selecting) {
                        LumaIconButton(LumaIcon.Close, stringResource(UiR.string.action_close), vm::clearSelection, background = palette.card, tint = palette.ink)
                        Text(
                            stringResource(R.string.album_selected_count, selected.size),
                            style = TextStyle(color = palette.ink, fontSize = 20.sp, fontWeight = FontWeight.Black),
                            modifier = Modifier.weight(1f).padding(start = 12.dp),
                        )
                        Text(
                            stringResource(R.string.album_select_all),
                            style = LumaType.Button,
                            color = palette.accent,
                            modifier = Modifier.clickable { vm.selectAll() }.padding(8.dp),
                        )
                    } else {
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
            }
            if (list != null && list.isEmpty()) {
                item(span = { GridItemSpan(2) }) {
                    Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        LumaIconGlyph(LumaIcon.Gallery, palette.mute, size = 48.dp)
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
                itemsIndexed(list, key = { _, id -> id }) { _, id ->
                    val s = cards[id]
                    if (s == null) {
                        Spacer(Modifier.height(PhotoSetCardHeight))
                        return@itemsIndexed
                    }
                    PhotoSetCard(
                        summary = s,
                        resolve = graph.store::resolve,
                        onClick = { if (selecting) vm.toggle(s.set.id) else onOpenSet(s.set.id) },
                        onLongClick = { if (selecting) vm.toggle(s.set.id) else vm.startSelecting(s.set.id) },
                        selecting = selecting,
                        selected = s.set.id in selected,
                    )
                }
            }
        }

        if (selecting) {
            val hasSelection = selected.isNotEmpty()
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(16.dp)
                    .shadow(8.dp, LumaShapes.Pill, spotColor = palette.spot)
                    .background(palette.card, LumaShapes.Pill)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ActionPill(stringResource(R.string.album_action_move), palette.ink, hasSelection) { showMove = true }
                ActionPill(stringResource(R.string.album_action_share), palette.ink, hasSelection) {
                    vm.share { toast.show(resources.getString(R.string.album_share_empty)) }
                }
                ActionPill(stringResource(R.string.album_action_delete), LumaColors.ErrorCoral, hasSelection) { confirmDelete = true }
            }
        }
    }

    ExportSheet(vm.shareGate, graph.store::resolve) { share, complete ->
        complete(ctx.launchShare(share.intent))
    }

    if (showMove) {
        MoveSheet(
            albums = userAlbums,
            currentAlbumId = (ref as? AlbumRef.User)?.id,
            canRemove = anyFiled,
            onMoveTo = { id ->
                showMove = false
                vm.moveTo(id, onMoved)
            },
            onRemove = {
                showMove = false
                vm.moveTo(null, onMoved)
            },
            onNewAlbum = {
                showMove = false
                showNewAlbum = true
            },
            onDismiss = { showMove = false },
        )
    }

    if (showNewAlbum) {
        AlbumNameDialog(
            title = stringResource(R.string.album_create_title),
            initial = "",
            onConfirm = { name ->
                vm.moveToNew(name) { r ->
                    if (r is LumaResult.Ok) showNewAlbum = false
                    onMoved(r)
                }
            },
            onDismiss = { showNewAlbum = false },
        )
    }

    if (confirmDelete) {
        ConfirmDeleteSetsDialog(
            count = selected.size,
            onConfirm = {
                confirmDelete = false
                vm.deleteSelected { failed ->
                    if (failed > 0) toast.show(resources.getString(R.string.sets_deleted_partial, failed))
                }
            },
            onDismiss = { confirmDelete = false },
        )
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

/** 多选底部悬浮操作栏中的单个胶囊按钮。 */
@Composable
private fun ActionPill(label: String, color: Color, enabled: Boolean, onClick: () -> Unit) {
    Text(
        label,
        style = LumaType.Button,
        color = color,
        modifier = Modifier
            .alpha(if (enabled) 1f else 0.4f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
    )
}
