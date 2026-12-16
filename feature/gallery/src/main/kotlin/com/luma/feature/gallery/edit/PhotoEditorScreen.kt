package com.luma.feature.gallery.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.luma.core.common.LumaResult
import com.luma.core.data.di.LumaGraph
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LocalLumaToast
import com.luma.core.designsystem.LumaType
import com.luma.core.model.edit.EditBlurMode
import com.luma.core.ui.localizedText
import com.luma.feature.gallery.R

/**
 * 照片编辑器主页面：顶部提供返回、重置、原图对比与保存操作，中间为实时预览与交互叠加层，
 * 底部根据当前页签切换裁剪、调色、滤镜、虚化与人像背景虚化控制面板。
 */
@Composable
fun PhotoEditorScreen(
    graph: LumaGraph,
    setId: Long,
    assetId: Long,
    onBack: () -> Unit,
    onSaved: () -> Unit,
) {
    val vm: PhotoEditorViewModel = viewModel(
        key = "editor-$setId-$assetId",
        factory = PhotoEditorViewModel.Factory(graph, setId, assetId),
    )
    val ctx = LocalContext.current
    val resources = LocalResources.current
    val toast = LocalLumaToast.current
    val palette = LocalLumaPalette.current
    val params by vm.params.collectAsState()
    val activeTab by vm.activeTab.collectAsState()
    val previewBitmap by vm.previewBitmap.collectAsState()
    val originalBitmap by vm.originalBitmap.collectAsState()
    val loadFailed by vm.loadFailed.collectAsState()
    val saving by vm.saving.collectAsState()
    val portraitState by vm.portraitState.collectAsState()

    var comparingOriginal by remember { mutableStateOf(false) }
    var activeAdjust by remember { mutableStateOf(AdjustField.BRIGHTNESS) }
    var activeGeomSlider by remember { mutableStateOf(GeometrySliderField.STRAIGHTEN) }

    Column(
        Modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        listOf(palette.nightTop, palette.nightMid, palette.nightBottom),
                        center = Offset(size.width / 2, size.height * 0.35f),
                        radius = size.maxDimension * 0.8f,
                    ),
                )
            }
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        EditorTopBar(
            canReset = !params.isIdentity,
            saving = saving,
            comparingOriginal = comparingOriginal,
            onBack = onBack,
            onReset = vm::reset,
            onToggleCompare = { comparingOriginal = !comparingOriginal },
            onSave = {
                vm.save { result ->
                    when (result) {
                        is LumaResult.Ok -> {
                            toast.show(resources.getString(R.string.editor_saved))
                            onSaved()
                        }
                        is LumaResult.Err -> {
                            toast.show(resources.getString(R.string.editor_save_failed, result.error.localizedText(ctx)))
                        }
                    }
                }
            },
        )

        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            val shown = if (comparingOriginal) originalBitmap else previewBitmap
            when {
                loadFailed -> Text(stringResource(R.string.editor_load_failed), style = LumaType.Body, color = palette.mute)
                shown == null -> CircularProgressIndicator(color = palette.accent)
                else -> EditorPreviewStage(
                    bitmap = shown,
                    params = params,
                    activeTab = activeTab,
                    comparingOriginal = comparingOriginal,
                    onCropChange = { l, t, r, b ->
                        vm.updateParams { it.copy(cropLeft = l, cropTop = t, cropRight = r, cropBottom = b) }
                    },
                    onBlurCenterChange = { cx, cy ->
                        vm.updateParams { it.copy(blurCenterX = cx, blurCenterY = cy) }
                    },
                )
            }
        }

        EditorControlPanel(activeTab, vm::selectTab) {
            when (activeTab) {
                EditorTab.CROP -> CropControls(
                    params = params,
                    activeSlider = activeGeomSlider,
                    onSelectSlider = { activeGeomSlider = it },
                    onSelectAspect = vm::setCropAspect,
                    onRotate90 = vm::rotate90,
                    onToggleFlip = vm::toggleFlip,
                    onUpdateParams = vm::updateParams,
                )
                EditorTab.ADJUST -> AdjustControls(
                    params = params,
                    activeField = activeAdjust,
                    onSelectField = { activeAdjust = it },
                    onUpdateParams = vm::updateParams,
                )
                EditorTab.FILTER -> FilterControls(
                    params = params,
                    onSelectPreset = vm::selectFilter,
                    onUpdateParams = vm::updateParams,
                )
                EditorTab.BLUR -> BlurControls(
                    params = params,
                    onSelectMode = vm::setBlurMode,
                    onUpdateParams = vm::updateParams,
                )
                EditorTab.PORTRAIT -> PortraitBlurControls(
                    params = params,
                    portraitState = portraitState,
                    onToggle = { enabled ->
                        vm.setBlurMode(if (enabled) EditBlurMode.PORTRAIT_BG else EditBlurMode.NONE)
                    },
                    onUpdateParams = vm::updateParams,
                )
            }
        }
    }
}

/** 工具区只随可用高度变化，短屏和大字体下让控件内部滚动，保留预览和页签。 */
@Composable
private fun EditorControlPanel(activeTab: EditorTab, onSelect: (EditorTab) -> Unit, controls: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.42f), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .padding(top = 12.dp, bottom = 6.dp),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val panelHeight = minOf(172.dp, maxHeight * 0.42f)
            key(activeTab) {
                Column(Modifier.fillMaxWidth().height(panelHeight).verticalScroll(rememberScrollState())) {
                    controls()
                }
            }
        }
        EditorTabBar(activeTab = activeTab, onSelect = onSelect)
    }
}
