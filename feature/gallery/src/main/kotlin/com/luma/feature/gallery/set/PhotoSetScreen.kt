package com.luma.feature.gallery.set

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.core.content.ContextCompat
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
import com.luma.core.model.camera.RecreateRules
import com.luma.core.model.media.MediaKind
import com.luma.core.model.photoset.PhotoSetItems
import com.luma.core.model.photoset.PhotoSetItem
import com.luma.core.ui.camera.ArcCameraSelector
import com.luma.core.ui.camera.ArcCenterY
import com.luma.core.ui.camera.CameraLabel
import com.luma.core.ui.localizedDescription
import com.luma.core.ui.localizedName
import com.luma.core.ui.localizedText
import com.luma.feature.gallery.R
import com.luma.feature.gallery.launchShare
import com.luma.feature.gallery.Export
import com.luma.feature.gallery.ExportSheet
import java.io.File
import kotlinx.coroutines.delay
import com.luma.core.ui.R as UiR

private const val HINTS = "luma_hints"
private const val KEY_SWIPE_HINT = "set_swipe_up_seen"

/** 判断底部弧形相机拨盘是否应该显示：需存在可用相机且初始指定资产不处于等待或不可用状态。 */
internal fun shouldShowPhotoSetDial(cameraCount: Int, initialSelectionPending: Boolean, initialAssetUnavailable: Boolean): Boolean =
    cameraCount > 0 && !initialSelectionPending && !initialAssetUnavailable

/**
 * 照片集详情页：支持左右滑动切换同集作品、向上甩动删除（带撤销条）、使用底部兼容相机拨盘二次创作，
 * 以及右上角菜单中的编辑、保存到系统相册与分享。
 */
@Composable
fun PhotoSetScreen(
    graph: LumaGraph,
    setId: Long,
    onBack: () -> Unit,
    initialAssetId: Long? = null,
    onEditPhoto: (setId: Long, assetId: Long) -> Unit = { _, _ -> },
) {
    val vm: PhotoSetViewModel = viewModel(key = "set-$setId", factory = PhotoSetViewModel.Factory(graph, setId))
    val ctx = LocalContext.current
    val resources = LocalResources.current
    val toast = LocalLumaToast.current
    val palette = LocalLumaPalette.current
    val loaded by vm.items.collectAsState()
    val cameras by vm.cameras.collectAsState()
    val undoVisible by vm.undoVisible.collectAsState()
    val items = loaded.orEmpty()

    // 当最后一条作品被删除且撤销窗口关闭时，照片集已为空，自动退出页面；
    // 若用户主动删除了通过 initialAssetId 定位的条目，会释放定位锁并同样允许空集退出。
    var closed by remember { mutableStateOf(false) }
    // Pager 的 pageCount/key lambda 可能跨重组持有旧引用，通过 rememberUpdatedState 始终读取最新列表
    val itemsState = rememberUpdatedState(items)
    val pager = rememberPagerState(pageCount = { itemsState.value.size })
    var initialAssetSelection by remember(initialAssetId) {
        mutableStateOf(
            initialAssetId?.let(InitialAssetSelection::Pending) ?: InitialAssetSelection.NotRequested,
        )
    }
    // 当列表加载或变更时解析 initialAssetId 所在页码，并在首次就绪时静默滚动过去
    LaunchedEffect(loaded, initialAssetId) {
        val previous = initialAssetSelection
        val resolved = previous.resolve(loaded)
        if (resolved != previous) initialAssetSelection = resolved
        previous.initialScrollPage(resolved)?.let { page ->
            if (pager.currentPage != page) pager.scrollToPage(page)
        }
    }
    val initialSelectionPending = initialAssetSelection is InitialAssetSelection.Pending
    val initialAssetUnavailable = initialAssetSelection is InitialAssetSelection.Unavailable
    LaunchedEffect(loaded, undoVisible, initialAssetId, initialAssetSelection) {
        if ((initialAssetId == null || initialAssetSelection is InitialAssetSelection.NotRequested) &&
            !closed && loaded?.isEmpty() == true && !undoVisible
        ) {
            closed = true
            onBack()
        }
    }
    val current = if (initialSelectionPending || initialAssetUnavailable) {
        null
    } else {
        items.getOrNull(pager.currentPage.coerceAtMost((items.size - 1).coerceAtLeast(0)))
    }
    var pendingExport by rememberSaveable(setId) { mutableStateOf<String?>(null) }
    var exportAuthorized by rememberSaveable(setId) { mutableStateOf(false) }
    ExportSheet(vm.exportGate, graph.store::resolve) { pending, complete ->
        when (pending) {
            is Export.Share -> complete(ctx.launchShare(pending.intent))
            is Export.Save -> vm.save(pending.assets) { result ->
                complete(result is LumaResult.Ok)
                toast.show(when (result) {
                    is LumaResult.Ok -> resources.getString(R.string.set_saved)
                    is LumaResult.Err -> resources.getString(R.string.set_save_failed, result.error.localizedText(ctx))
                })
            }
        }
    }
    val requestWrite = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        exportAuthorized = granted
        if (!granted) {
            pendingExport = null
            toast.show(resources.getString(R.string.set_export_permission_needed))
        }
    }
    LaunchedEffect(exportAuthorized, loaded, pendingExport) {
        if (exportAuthorized && loaded != null) {
            val item = items.firstOrNull { it.key == pendingExport }
            exportAuthorized = false
            pendingExport = null
            val assets = item?.let(PhotoSetItems::exportAssets).orEmpty()
            if (assets.isNotEmpty()) vm.exportGate.request(Export.Save(assets))
            else toast.show(resources.getString(R.string.photos_asset_unavailable))
        }
    }
    var tiles by remember { mutableStateOf<Pair<List<File>, Int>?>(null) }
    var viewing by remember { mutableStateOf<File?>(null) }
    var dialIndex by remember { mutableIntStateOf(0) }
    var dialFocusIndex by remember { mutableIntStateOf(0) }
    var dialDragging by remember { mutableStateOf(false) }
    var cameraLabelVisible by remember { mutableStateOf(true) }
    // 发起二创前先置为 true，待新生成的作品插入列表顶部时自动平滑滚动到第 0 页
    var jumpToFirst by remember { mutableStateOf(false) }

    LaunchedEffect(items.firstOrNull()?.key) {
        if (jumpToFirst && items.isNotEmpty()) {
            pager.animateScrollToPage(0)
            jumpToFirst = false
        }
    }
    LaunchedEffect(current?.key) { current?.let(vm::markViewed) }

    val source = current?.let { PhotoSetItems.primaryAsset(it) }
    // 仅筛选支持当前媒体类型（图片/视频）进行再创作的相机
    val dialCameras = remember(cameras, source?.kind) {
        source?.let { s -> cameras.filter { RecreateRules.canRecreate(it, s.kind) } }.orEmpty()
    }
    LaunchedEffect(dialCameras.size) {
        dialIndex = dialIndex.coerceIn(0, (dialCameras.size - 1).coerceAtLeast(0))
        dialFocusIndex = dialIndex
    }
    LaunchedEffect(dialIndex, dialCameras.size, dialDragging) {
        cameraLabelVisible = dialCameras.isNotEmpty()
        if (!dialDragging && dialCameras.isNotEmpty()) {
            delay(1_400)
            cameraLabelVisible = false
        }
    }
    val dialCamera = dialCameras.getOrNull(if (dialDragging) dialFocusIndex else dialIndex)
    val cameraLabelAlpha by animateFloatAsState(
        if (cameraLabelVisible) 1f else 0f,
        tween(500),
        label = "photoSetCameraLabel",
    )

    val hints = remember { ctx.getSharedPreferences(HINTS, Context.MODE_PRIVATE) }
    val showSwipeHint = remember { !hints.getBoolean(KEY_SWIPE_HINT, false) }
    DisposableEffect(Unit) { onDispose { hints.edit().putBoolean(KEY_SWIPE_HINT, true).apply() } }

    BoxWithConstraints(
        Modifier.fillMaxSize().drawBehind {
            drawRect(
                Brush.radialGradient(
                    listOf(palette.nightTop, palette.nightMid, palette.nightBottom),
                    center = Offset(size.width / 2, size.height * 0.35f),
                    radius = size.maxDimension * 0.75f,
                ),
            )
        },
    ) {
        val dialHeight = maxHeight * 0.12f + ArcCenterY
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                LumaIconButton(LumaIcon.Back, stringResource(UiR.string.action_back), onBack)
                Spacer(Modifier.weight(1f))
                if (!initialSelectionPending && !initialAssetUnavailable) {
                    ShareMenu(
                        onSave = {
                            current?.let { item ->
                                val assets = PhotoSetItems.exportAssets(item)
                                if (assets.isEmpty()) {
                                    toast.show(resources.getString(R.string.photos_asset_unavailable))
                                } else if (Build.VERSION.SDK_INT <= 28 && ContextCompat.checkSelfPermission(
                                        ctx, Manifest.permission.WRITE_EXTERNAL_STORAGE,
                                    ) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    pendingExport = item.key
                                    requestWrite.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                                } else vm.exportGate.request(Export.Save(assets))
                            }
                        },
                        onShare = {
                            val request = current?.let(vm::shareRequest)
                            if (request == null) toast.show(resources.getString(R.string.album_share_empty))
                            else vm.exportGate.request(request)
                        },
                        onEdit = source?.takeIf { it.kind == MediaKind.IMAGE }?.let { asset ->
                            { onEditPhoto(setId, asset.id) }
                        },
                    )
                }
            }
            if (initialSelectionPending) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = palette.accent)
                }
            } else if (initialAssetUnavailable) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.photos_asset_unavailable),
                        style = LumaType.Body,
                        color = palette.mute,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                }
            } else {
                HorizontalPager(
                    state = pager,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(horizontal = 44.dp),
                    pageSpacing = 14.dp,
                    key = { itemsState.value.getOrNull(it)?.key ?: it },
                ) { page ->
                    val item = itemsState.value.getOrNull(page) ?: return@HorizontalPager
                    ItemPage(
                        item = item,
                        file = vm::file,
                        videoFile = vm::videoFile,
                        onDelete = {
                            initialAssetSelection.requestedAssetId()
                                ?.takeIf { PhotoSetItems.containsAsset(item, it) }
                                ?.let { assetId -> initialAssetSelection = initialAssetSelection.assetDeleted(assetId) }
                            vm.delete(item)
                        },
                        onOpenTiles = { list, i -> tiles = list to i },
                        onOpenPhoto = { photo -> viewing = photo },
                        onRetry = vm::retry,
                    )
                }
                PageDots(items.size, pager.currentPage, Modifier.align(Alignment.CenterHorizontally).padding(top = 14.dp))
                if (showSwipeHint && items.isNotEmpty()) SwipeHint(Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp))
            }
            Spacer(Modifier.height(if (initialSelectionPending || initialAssetUnavailable) 16.dp else dialHeight + 36.dp))
        }

        AnimatedVisibility(
            visible = undoVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = dialHeight + 8.dp),
        ) {
            Row(
                Modifier.background(Color.Black.copy(alpha = 0.6f), LumaShapes.Pill).padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.set_deleted), style = LumaType.Button, color = Color.White)
                Text(stringResource(R.string.set_undo), style = LumaType.Button.copy(fontWeight = FontWeight.Black), color = LumaColors.Brass, modifier = Modifier.clickable { vm.undoDelete() })
            }
        }

        if (shouldShowPhotoSetDial(dialCameras.size, initialSelectionPending, initialAssetUnavailable)) {
            ArcCameraSelector(
                cameras = dialCameras,
                selectedIndex = dialIndex,
                recording = false,
                onSelect = { dialIndex = it; dialFocusIndex = it },
                onFocusChange = { index, dragging ->
                    dialFocusIndex = index
                    dialDragging = dragging
                },
                onShutterTap = {
                    val cam = dialCameras.getOrNull(dialIndex)
                    val item = current
                    if (cam != null && item != null) {
                        // 在插入数据库前提前标记，确保新作品落库出现在第 0 页时立即滚动过去
                        jumpToFirst = true
                        vm.recreate(item, cam) { r ->
                            when (r) {
                                is LumaResult.Ok -> toast.show(resources.getString(R.string.set_recreating, cam.localizedName(ctx)))
                                is LumaResult.Err -> {
                                    jumpToFirst = false
                                    toast.show(r.error.localizedText(ctx))
                                }
                            }
                        }
                    }
                },
                onShutterDoubleTap = {},
                onShutterLongPress = {},
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(dialHeight),
            )
            dialCamera?.let { activeCamera ->
                CameraLabel(
                    name = activeCamera.localizedName(ctx),
                    description = activeCamera.localizedDescription(ctx),
                    rotation = 0f,
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .padding(bottom = dialHeight + 10.dp)
                        .alpha(cameraLabelAlpha),
                )
            }
        }
    }

    tiles?.let { (list, start) -> GridTileViewer(list, start) { tiles = null } }
    viewing?.let { photo -> PhotoViewer(photo) { viewing = null } }
}

/** 首次进入照片集时展示的“向上滑动可删除”浮动引导箭头。 */
@Composable
private fun SwipeHint(modifier: Modifier) {
    val label = stringResource(R.string.set_swipe_hint)
    val lift by rememberInfiniteTransition(label = "swipeHint")
        .animateFloat(0f, -8f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "swipeHintLift")
    Box(modifier.offset(y = lift.dp).semantics { contentDescription = label }.graphicsLayer { rotationZ = 90f }) {
        LumaIconGlyph(LumaIcon.Back, Color.White.copy(alpha = 0.7f), size = 22.dp)
    }
}
