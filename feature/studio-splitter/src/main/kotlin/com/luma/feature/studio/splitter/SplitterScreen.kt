package com.luma.feature.studio.splitter

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.luma.core.model.work.SplitParams
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.luma.core.common.lumaError
import com.luma.core.ui.localizedText
import com.luma.core.ui.R as UiR

/** Choose an image and a rows x columns grid (1..9 each); the work is enqueued and the reveal opens for it. */
@Composable
fun SplitterScreen(graph: LumaGraph, onBack: () -> Unit, onCreated: (Long) -> Unit) {
    val toast = LocalLumaToast.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val images by graph.media.observeByKinds(MediaKind.IMAGE).collectAsState(initial = emptyList())
    var selected by remember { mutableStateOf<Long?>(null) }
    var rows by remember { mutableIntStateOf(3) }
    var cols by remember { mutableIntStateOf(3) }

    LightGallerySurface {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LumaIconButton(LumaIcon.Back, stringResource(UiR.string.action_back), onBack, background = LumaColors.SurfaceLight, tint = LumaColors.InkLight)
                Text("  " + stringResource(R.string.splitter_title), style = LumaType.PageTitle, color = LumaColors.InkLight)
            }
            SectionTitle(stringResource(R.string.splitter_pick))
            AssetPickerGrid(images, { graph.store.resolve(it) }, setOfNotNull(selected), { selected = it.id }, Modifier.weight(1f))
            Stepper(stringResource(R.string.splitter_rows), rows) { rows = it }
            Stepper(stringResource(R.string.splitter_columns), cols) { cols = it }
            PrimaryPillButton(stringResource(R.string.splitter_create, rows * cols), modifier = Modifier.fillMaxWidth().padding(top = 12.dp), enabled = selected != null, onClick = {
                val id = selected ?: return@PrimaryPillButton
                scope.launch {
                    runCatching { graph.works.createSplit(SplitParams(id, rows, cols)) }
                        .onSuccess(onCreated)
                        .onFailure { toast.show(ctx.getString(R.string.studio_create_failed, it.lumaError.localizedText(ctx))) }
                }
            })
        }
    }
}

@Composable
private fun Stepper(label: String, value: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = LumaType.Button, color = LumaColors.InkLight)
        Row(verticalAlignment = Alignment.CenterVertically) {
            LumaIconButton(LumaIcon.Minus, stringResource(R.string.splitter_decrease, label), { onChange((value - 1).coerceAtLeast(1)) }, background = LumaColors.SurfaceLight, tint = LumaColors.InkLight)
            Text("  $value  ", style = LumaType.Button, color = LumaColors.InkLight)
            LumaIconButton(LumaIcon.Plus, stringResource(R.string.splitter_increase, label), { onChange((value + 1).coerceAtMost(9)) }, background = LumaColors.SurfaceLight, tint = LumaColors.InkLight)
        }
    }
}
