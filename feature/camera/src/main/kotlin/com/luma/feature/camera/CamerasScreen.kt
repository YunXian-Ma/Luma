package com.luma.feature.camera

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.viewmodel.compose.viewModel
import com.luma.core.common.LumaError
import com.luma.core.data.di.LumaGraph
import com.luma.core.designsystem.LocalBottomBarInset
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LocalLumaToast
import com.luma.core.designsystem.LumaType
import com.luma.core.model.camera.CameraProfile
import com.luma.core.ui.localizedName
import com.luma.core.ui.localizedText
import com.luma.feature.camera.manage.BagHeader
import com.luma.feature.camera.manage.CategoryTabs
import com.luma.feature.camera.manage.FloatingLensDock
import com.luma.feature.camera.manage.LensCard
import com.luma.feature.camera.manage.LensDetailDialog
import com.luma.feature.camera.manage.LensDockOrganizerSheet
import com.luma.feature.camera.manage.UnlockDialog
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * 相机包与镜头底座管理页：
 * 协调分类横向分页、镜头装卸、长按拖拽放入底部镜头底座（Dock）以及底座排序整理弹窗。
 */
@Composable
fun CamerasScreen(graph: LumaGraph) {
    val vm: CamerasViewModel = viewModel(factory = CamerasViewModel.Factory(graph))
    val ctx = LocalContext.current
    val resources = LocalResources.current
    val toast = LocalLumaToast.current
    val haptics = LocalHapticFeedback.current
    val palette = LocalLumaPalette.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val stored by vm.cameras.collectAsState()
    val categories by vm.categories.collectAsState()
    var order by remember { mutableStateOf(stored) }
    var unlockedOnly by remember { mutableStateOf(false) }

    var draggedId by remember { mutableStateOf<Long?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var dragPointerInRoot by remember { mutableStateOf<Offset?>(null) }
    var draggedWidthPx by remember { mutableFloatStateOf(0f) }

    var dockBounds by remember { mutableStateOf<Rect?>(null) }
    val dockSlotCenters = remember { mutableStateMapOf<Long, Float>() }
    val cardRoots = remember { mutableStateMapOf<Long, Pair<Offset, Size>>() }

    var dockExpanded by remember { mutableStateOf(false) }
    var detailCamera by remember { mutableStateOf<CameraProfile?>(null) }
    var unlocking by remember { mutableStateOf<CameraProfile?>(null) }
    var downloadingCameraId by remember { mutableStateOf<Long?>(null) }

    // 拖拽未进行时同步持久化顺序到本地临时列表，避免拖拽过程中被流刷新打断
    LaunchedEffect(stored) { if (draggedId == null) order = stored }

    fun onFailure(error: LumaError) {
        toast.show(error.localizedText(ctx))
        order = vm.cameras.value
    }

    val onDial = remember(order) { order.filter { it.isEnabled && it.isUnlocked } }
    val dialPositions = remember(onDial) { onDial.withIndex().associate { (idx, cam) -> cam.id to idx + 1 } }
    // 手指进入底部底座外扩 24px 命中区时高亮提示可放置
    val hoveringDock = draggedId != null && dragPointerInRoot != null &&
        dockBounds?.inflate(24f)?.contains(dragPointerInRoot!!) == true

    // 根据指针横坐标与底座各槽位中心点对比，计算应插入的目标相机 ID（null 表示追加到末尾）
    fun dockInsertTargetId(pointerX: Float): Long? {
        val sorted = onDial.mapNotNull { cam -> dockSlotCenters[cam.id]?.let { cx -> cam.id to cx } }
        return sorted.firstOrNull { (_, cx) -> pointerX < cx }?.first
    }

    // 切换镜头在转盘上的启用状态；未解锁镜头则先弹出解锁对话框
    fun toggleMount(camera: CameraProfile) {
        if (!camera.isUnlocked) {
            unlocking = camera
            return
        }
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        vm.setApplied(camera, !camera.isEnabled, ::onFailure)
    }

    // 将镜头设为默认（移动至列表首位并启用）
    fun makeDefault(camera: CameraProfile) {
        if (!camera.isUnlocked) {
            unlocking = camera
            return
        }
        val next = order.toMutableList()
        val from = next.indexOfFirst { it.id == camera.id }
        if (from >= 0) {
            val moved = next.removeAt(from)
            next.add(0, moved.copy(isEnabled = true))
            order = next
            vm.addToDialAt(camera, next.map { it.id }, ::onFailure)
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    // 结束长按拖拽：若松手位置落在底座区域内，则启用并插入到对应槽位顺序
    fun dropCard() {
        val id = draggedId
        val pointer = dragPointerInRoot
        val droppedInDock = id != null && pointer != null &&
            dockBounds?.inflate(24f)?.contains(pointer) == true
        draggedId = null
        dragOffset = Offset.Zero
        dragPointerInRoot = null

        if (droppedInDock && id != null) {
            val cam = order.firstOrNull { it.id == id } ?: return
            if (!cam.isUnlocked) {
                unlocking = cam
                return
            }
            val next = order.toMutableList()
            val from = next.indexOfFirst { it.id == id }
            if (from >= 0) {
                val targetDialId = dockInsertTargetId(pointer!!.x)
                val removed = next.removeAt(from)
                val to = if (targetDialId == null) {
                    val lastDialIdx = next.indexOfLast { it.isEnabled && it.isUnlocked }
                    if (lastDialIdx >= 0) lastDialIdx + 1 else 0
                } else {
                    next.indexOfFirst { it.id == targetDialId }.coerceAtLeast(0)
                }
                next.add(to, removed.copy(isEnabled = true))
                order = next
                vm.addToDialAt(cam, next.map { it.id }, ::onFailure)
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }
    }

    val pageCount = 1 + categories.size
    val pagerState = rememberPagerState(pageCount = { pageCount })
    val draggedCamera = draggedId?.let { id -> order.firstOrNull { it.id == id } }
    val dockBottomPadding = LocalBottomBarInset.current + 10.dp

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BagHeader(
                owned = order.count { it.isUnlocked },
                total = order.size,
                unlockedOnly = unlockedOnly,
                onToggleUnlockedOnly = { unlockedOnly = !unlockedOnly },
            )

            CategoryTabs(
                categories = categories,
                cameras = order,
                selectedPage = pagerState.currentPage,
                onSelectPage = { page -> scope.launch { pagerState.animateScrollToPage(page) } },
            )

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                pageSpacing = 16.dp,
            ) { page ->
                val categoryId = if (page == 0) null else categories.getOrNull(page - 1)?.id
                val items = remember(order, categoryId, unlockedOnly) {
                    order.filter { cam ->
                        (categoryId == null || cam.categoryId == categoryId) &&
                            (!unlockedOnly || cam.isUnlocked)
                    }
                }
                if (items.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            stringResource(R.string.camera_bag_empty),
                            style = LumaType.Body,
                            color = palette.mute,
                        )
                    }
                } else {
                    val gridState = rememberLazyGridState()
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        state = gridState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 4.dp, bottom = dockBottomPadding + 88.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        itemsIndexed(items, key = { _, cam -> cam.id }) { _, camera ->
                            val isDragging = camera.id == draggedId
                            LensCard(
                                camera = camera,
                                dialPosition = dialPositions[camera.id],
                                dragging = false,
                                onTap = {
                                    if (camera.isUnlocked) detailCamera = camera else unlocking = camera
                                },
                                onDoubleTap = { toggleMount(camera) },
                                onToggleMount = { toggleMount(camera) },
                                modifier = Modifier
                                    .animateItem()
                                    .alpha(if (isDragging) 0.25f else 1f)
                                    .onGloballyPositioned { coords ->
                                        cardRoots[camera.id] = coords.positionInRoot() to Size(
                                            coords.size.width.toFloat(),
                                            coords.size.height.toFloat(),
                                        )
                                    }
                                    .pointerInput(camera.id) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = { localOffset ->
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                val (rootPos, rootSize) = cardRoots[camera.id] ?: (Offset.Zero to Size.Zero)
                                                draggedId = camera.id
                                                dragOffset = Offset.Zero
                                                dragPointerInRoot = rootPos + localOffset
                                                draggedWidthPx = rootSize.width
                                            },
                                            onDrag = { change, amount ->
                                                change.consume()
                                                dragOffset += amount
                                                dragPointerInRoot = dragPointerInRoot?.plus(amount)
                                            },
                                            onDragEnd = ::dropCard,
                                            onDragCancel = ::dropCard,
                                        )
                                    },
                            )
                        }
                    }
                }
            }
        }

        FloatingLensDock(
            cameras = onDial,
            dropHighlight = hoveringDock,
            dropLabel = if (draggedCamera?.isEnabled == true && draggedCamera.isUnlocked) {
                stringResource(R.string.camera_dock_drop_move)
            } else {
                stringResource(R.string.camera_dock_drop_add)
            },
            onBoundsChanged = { dockBounds = it },
            onSlotCenterChanged = { id, cx -> dockSlotCenters[id] = cx },
            onOpenOrganizer = { dockExpanded = true },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 18.dp)
                .padding(bottom = dockBottomPadding),
        )

        // 悬浮在最上层的拖拽跟手幽灵卡片，悬停到底座上方时缩小预览
        if (draggedCamera != null && draggedWidthPx > 0f) {
            val basePos = cardRoots[draggedCamera.id]?.first ?: Offset.Zero
            val widthDp = with(density) { draggedWidthPx.toDp() }
            LensCard(
                camera = draggedCamera,
                dialPosition = dialPositions[draggedCamera.id],
                dragging = true,
                onTap = {},
                onDoubleTap = {},
                onToggleMount = {},
                modifier = Modifier
                    .width(widthDp)
                    .zIndex(20f)
                    .offset {
                        IntOffset(
                            (basePos.x + dragOffset.x).roundToInt(),
                            (basePos.y + dragOffset.y).roundToInt(),
                        )
                    }
                    .graphicsLayer {
                        val s = if (hoveringDock) 0.68f else 1.04f
                        scaleX = s
                        scaleY = s
                        alpha = 0.95f
                    },
            )
        }
    }

    if (dockExpanded) {
        LensDockOrganizerSheet(
            allCameras = order,
            onDial = onDial,
            onDismiss = { dockExpanded = false },
            onReorder = { nextOrder ->
                order = nextOrder
                vm.reorder(nextOrder.map { it.id }, ::onFailure)
            },
            onMakeDefault = ::makeDefault,
            onRemove = { cam -> vm.setApplied(cam, false, ::onFailure) },
        )
    }

    detailCamera?.let { selected ->
        val live = order.firstOrNull { it.id == selected.id } ?: selected
        LensDetailDialog(
            camera = live,
            dialPosition = dialPositions[live.id],
            onDismiss = { detailCamera = null },
            onToggleMount = {
                toggleMount(live)
                detailCamera = null
            },
            onMakeDefault = {
                makeDefault(live)
                detailCamera = null
            },
        )
    }

    unlocking?.let { camera ->
        UnlockDialog(
            camera = camera,
            isDownloading = downloadingCameraId == camera.id,
            onUnlocked = {
                downloadingCameraId = camera.id
                vm.unlock(
                    camera = camera,
                    onFailure = { error ->
                        downloadingCameraId = null
                        unlocking = null
                        onFailure(error)
                    },
                    onSuccess = {
                        downloadingCameraId = null
                        toast.show(resources.getString(R.string.camera_unlock_done, camera.localizedName(ctx)))
                        unlocking = null
                    },
                )
            },
            onDismiss = {
                downloadingCameraId = null
                unlocking = null
            },
        )
    }
}
