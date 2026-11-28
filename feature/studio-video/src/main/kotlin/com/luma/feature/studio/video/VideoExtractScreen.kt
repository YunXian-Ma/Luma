package com.luma.feature.studio.video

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
import com.luma.core.model.work.FrameParams
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.luma.core.common.lumaError
import com.luma.core.ui.localizedText
import com.luma.core.ui.R as UiR

private val INTERVALS = listOf(500L, 1000L, 2000L)

/** Extract still frames from a library video at a fixed interval (0.5 / 1 / 2 s). */
@Composable
fun VideoExtractScreen(graph: LumaGraph, onBack: () -> Unit, onCreated: (Long) -> Unit) {
    val toast = LocalLumaToast.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val videos by graph.media.observeByKinds(MediaKind.VIDEO).collectAsState(initial = emptyList())
    var selected by remember { mutableStateOf<Long?>(null) }
    var interval by remember { mutableStateOf(1000L) }

    LightGallerySurface {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LumaIconButton(LumaIcon.Back, stringResource(UiR.string.action_back), onBack, background = LumaColors.SurfaceLight, tint = LumaColors.InkLight)
                Text("  " + stringResource(R.string.frames_title), style = LumaType.PageTitle, color = LumaColors.InkLight)
            }
            SectionTitle(stringResource(R.string.frames_pick))
            AssetPickerGrid(videos, { graph.store.resolve(it.let { p -> p }) }, setOfNotNull(selected), { selected = it.id }, Modifier.weight(1f))
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                INTERVALS.forEach { ms ->
                    PrimaryPillButton("${ms / 1000f}s", { interval = ms }, Modifier.weight(1f), accent = interval == ms)
                }
            }
            PrimaryPillButton(stringResource(R.string.frames_create), modifier = Modifier.fillMaxWidth(), enabled = selected != null, onClick = {
                val id = selected ?: return@PrimaryPillButton
                scope.launch {
                    runCatching { graph.works.createFrames(FrameParams(sourceAssetId = id, intervalMs = interval)) }
                        .onSuccess(onCreated)
                        .onFailure { toast.show(ctx.getString(R.string.studio_create_failed, it.lumaError.localizedText(ctx))) }
                }
            })
        }
    }
}
