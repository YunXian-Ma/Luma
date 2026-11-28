package com.luma.feature.reveal

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.luma.core.common.LumaResult
import com.luma.core.data.di.LumaGraph
import com.luma.core.designsystem.DarkCameraSurface
import com.luma.core.designsystem.LocalLumaToast
import com.luma.core.designsystem.LocalMedia
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconButton
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.designsystem.PrimaryPillButton
import com.luma.core.model.work.WorkKind
import com.luma.core.model.work.WorkWithAssets
import com.luma.service.ads.RewardedExportGate
import kotlinx.coroutines.launch

private const val SCAN_MS = 1500

/**
 * Result page: a blue scan beam (#2F5BFF, 1.5 s) reveals the output, then mode-specific toolbars
 * and the save / share / keep bar appear. Export goes through the rewarded gate first.
 */
@Composable
fun RevealScreen(graph: LumaGraph, gate: RewardedExportGate, workId: Long, onClose: () -> Unit, onReedit: (WorkWithAssets) -> Unit) {
    val ctx = LocalContext.current
    val toast = LocalLumaToast.current
    val scope = rememberCoroutineScope()
    val work by graph.works.observe(workId).collectAsState(initial = null)
    val progress = remember { Animatable(0f) }
    var index by remember { mutableIntStateOf(0) }
    var showGate by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(workId) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(SCAN_MS, easing = LinearEasing))
        graph.works.markViewed(workId)
    }

    val w = work
    val outputs = w?.outputs.orEmpty()
    val current = outputs.getOrNull(index)

    fun exportAll(share: Boolean) {
        val list = if (share) outputs else outputs
        if (list.isEmpty()) return
        scope.launch {
            busy = true
            val ok = gate.requestReward()
            gate.reset()
            showGate = false
            if (!ok) {
                toast.show("广告加载失败，请稍后重试")
            } else if (share) {
                ctx.startActivity(graph.works.shareIntent(list))
            } else {
                when (val r = graph.works.saveAllToGallery(list)) {
                    is LumaResult.Ok -> toast.show("已保存 ${r.value} 个文件到相册")
                    is LumaResult.Err -> toast.show("保存失败：${r.message}")
                }
            }
            busy = false
        }
    }

    DarkCameraSurface(black = true) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                LumaIconButton(LumaIcon.Close, "关闭", onClose)
                Text("  ${w?.displayName ?: ""}", style = LumaType.TopBar, color = Color.White, modifier = Modifier.weight(1f))
                if (w != null && w.work.kind != WorkKind.CAMERA_PHOTO) {
                    Text("再编辑", style = LumaType.Button, color = Color.White, modifier = Modifier.clickable { onReedit(w) }.padding(8.dp))
                }
            }

            // Reveal stage: the beam sweeps left to right and uncovers the output behind it.
            Box(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp)
                    .drawWithContent {
                        clipRect(right = size.width * progress.value) { this@drawWithContent.drawContent() }
                        if (progress.value < 1f) {
                            drawRect(LumaColors.AccentBlue, Offset(size.width * progress.value - 2.dp.toPx(), 0f), Size(4.dp.toPx(), size.height))
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                LocalMedia(current?.let { graph.store.resolve(it.storagePath) }, Modifier.fillMaxSize(), ContentScale.Fit)
            }

            if (w != null && progress.value >= 1f) {
                when (w.work.kind) {
                    WorkKind.IMAGE_SPLIT, WorkKind.VIDEO_FRAMES -> LazyRow(
                        Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        itemsIndexed(outputs) { i, o ->
                            Box(
                                Modifier.width(64.dp).height(64.dp).clip(LumaShapes.Tile)
                                    .background(if (i == index) LumaColors.AccentBlue else LumaColors.CamItemBg).padding(if (i == index) 2.dp else 0.dp)
                                    .clickable { index = i },
                            ) {
                                LocalMedia(graph.store.resolve(o.storagePath), Modifier.fillMaxSize())
                                Text("${i + 1}", style = LumaType.Tiny, color = Color.White, modifier = Modifier.align(Alignment.TopStart).padding(3.dp))
                            }
                        }
                    }
                    WorkKind.GIF -> Text(
                        "循环播放 · ${current?.fileSizeBytes?.div(1024) ?: 0} KB", style = LumaType.Caption, color = Color(0xCCFFFFFF),
                        modifier = Modifier.fillMaxWidth().padding(10.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    else -> Unit
                }
            }

            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryPillButton("保存到相册", { showGate = true; exportAll(share = false) }, Modifier.weight(1.6f), enabled = !busy && outputs.isNotEmpty())
                PrimaryPillButton("分享", { showGate = true; exportAll(share = true) }, Modifier.weight(1f), enabled = !busy && outputs.isNotEmpty(), accent = false)
                PrimaryPillButton("收入图库", onClose, Modifier.weight(1f), accent = false)
            }
        }

        if (showGate) {
            Box(Modifier.fillMaxSize().background(LumaColors.OverlayScrim), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.clip(LumaShapes.Sheet).background(LumaColors.ModalCard).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val state by gate.state.collectAsState()
                    Text("观看广告以导出", style = LumaType.Section, color = Color.White)
                    Text(state.name, style = LumaType.Caption, color = Color(0xCCFFFFFF), modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
    }
}
