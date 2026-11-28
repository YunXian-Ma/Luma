package com.luma.feature.gallery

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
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
import com.luma.core.model.media.MediaAsset
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.luma.core.ui.localizedText
import com.luma.core.ui.R as UiR

/** Original photo detail with the works derived from it. Deleting is blocked while works reference it. */
@Composable
fun OriginalDetailScreen(graph: LumaGraph, assetId: Long, onBack: () -> Unit, onOpenWork: (Long) -> Unit) {
    val toast = LocalLumaToast.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var asset by remember { mutableStateOf<MediaAsset?>(null) }
    LaunchedEffect(assetId) { asset = graph.media.get(assetId) }
    val works by graph.works.observeForOriginal(assetId).collectAsState(initial = emptyList())

    DarkCameraSurface {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LumaIconButton(LumaIcon.Back, stringResource(UiR.string.action_back), onBack)
                Text("  " + stringResource(R.string.original_title), style = LumaType.PageTitle, color = androidx.compose.ui.graphics.Color.White)
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                LocalMedia(asset?.let { graph.store.resolve(it.storagePath) }, Modifier.fillMaxSize(), ContentScale.Fit)
            }
            Text(stringResource(R.string.original_works), style = LumaType.Section, color = androidx.compose.ui.graphics.Color.White)
            LazyRow(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(works, key = { it.work.id }) { w ->
                    val cover = w.outputs.firstOrNull() ?: w.inputs.firstOrNull()
                    Box(Modifier.height(88.dp).aspectRatio(3f / 4f).clip(LumaShapes.WorkCover).background(LumaColors.CamItemBg).clickable { onOpenWork(w.work.id) }) {
                        LocalMedia(cover?.let { graph.store.resolve(it.storagePath) }, Modifier.fillMaxSize())
                    }
                }
            }
            PrimaryPillButton(
                stringResource(R.string.original_delete), accent = false, modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val a = asset ?: return@PrimaryPillButton
                    scope.launch {
                        when (val r = graph.media.delete(a)) {
                            is com.luma.core.common.LumaResult.Ok -> onBack()
                            is com.luma.core.common.LumaResult.Err -> toast.show(r.error.localizedText(ctx))
                        }
                    }
                },
            )
        }
    }
}
