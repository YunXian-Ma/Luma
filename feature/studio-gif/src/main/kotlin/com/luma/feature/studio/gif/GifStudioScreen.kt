package com.luma.feature.studio.gif

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.luma.core.data.di.LumaGraph
import com.luma.core.designsystem.AssetPickerGrid
import com.luma.core.designsystem.LightGallerySurface
import com.luma.core.designsystem.LocalLumaToast
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconButton
import com.luma.core.designsystem.LumaType
import com.luma.core.designsystem.PrimaryPillButton
import com.luma.core.designsystem.SectionTitle
import com.luma.core.model.media.MediaKind
import com.luma.core.model.work.GifParams
import kotlinx.coroutines.launch

private val SPEEDS = listOf(0.5f, 1f, 2f)

/** Build a GIF from several images (in tap order) or from one video. Speed and loop are adjustable. */
@Composable
fun GifStudioScreen(graph: LumaGraph, onBack: () -> Unit, onCreated: (Long) -> Unit) {
    val toast = LocalLumaToast.current
    val scope = rememberCoroutineScope()
    val assets by graph.media.observeByKinds(MediaKind.IMAGE, MediaKind.VIDEO).collectAsState(initial = emptyList())
    var picked by remember { mutableStateOf(listOf<Long>()) }
    var speed by remember { mutableStateOf(1f) }
    var loop by remember { mutableStateOf(true) }

    LightGallerySurface {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LumaIconButton(LumaIcon.Back, "返回", onBack, background = LumaColors.SurfaceLight, tint = LumaColors.InkLight)
                Text("  GIF 工作室", style = LumaType.PageTitle, color = LumaColors.InkLight)
            }
            SectionTitle("选择素材（多张图片或单个视频）")
            AssetPickerGrid(assets, { graph.store.resolve(it) }, picked.toSet(), { a ->
                picked = if (a.id in picked) picked - a.id else picked + a.id
            }, Modifier.weight(1f))
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SPEEDS.forEach { s ->
                    PrimaryPillButton("${s}x", { speed = s }, Modifier.weight(1f), accent = speed == s)
                }
                PrimaryPillButton(if (loop) "循环" else "单次", { loop = !loop }, Modifier.weight(1f), accent = loop)
            }
            PrimaryPillButton("生成 GIF", modifier = Modifier.fillMaxWidth(), enabled = picked.isNotEmpty(), onClick = {
                scope.launch {
                    runCatching { graph.works.createGif(GifParams(sourceAssetIds = picked, speed = speed, loop = loop)) }
                        .onSuccess(onCreated)
                        .onFailure { toast.show("创建失败：${it.message}") }
                }
            })
        }
    }
}
