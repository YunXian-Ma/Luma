package com.luma.feature.gallery

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luma.core.common.LumaError
import com.luma.core.common.LumaResult
import com.luma.core.data.di.LumaGraph
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LocalMedia
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconButton
import com.luma.core.designsystem.LumaIconGlyph
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.model.photoset.PhotoTimelineEntry
import com.luma.core.model.photoset.TimeMoment
import com.luma.core.model.photoset.groupTimeMoments
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import com.luma.core.ui.R as UiR

/**
 * 单个时光合集的详情页：以 3 列网格展示该合集内的所有照片，点击单张照片可打开对应的照片集并定位到该图。
 */
@Composable
fun MomentDetailScreen(
    graph: LumaGraph,
    momentKey: String,
    onBack: () -> Unit,
    onOpenPhoto: (setId: Long, assetId: Long) -> Unit,
) {
    val palette = LocalLumaPalette.current
    val zone = ZoneId.systemDefault()
    val locale = LocalConfiguration.current.locales[0]
    val formats = remember(locale, zone) { momentDateFormats(locale, zone) }
    val photoTimes = remember(locale, zone) {
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM).withLocale(locale).withZone(zone)
    }
    var retryToken by remember(graph) { mutableIntStateOf(0) }
    val state by remember(graph, retryToken) {
        graph.media.observeMomentPhotos()
            .map<List<PhotoTimelineEntry>, LumaResult<List<PhotoTimelineEntry>>> { LumaResult.Ok(it) }
            .catch { error ->
                Log.e("LumaMomentDetail", "Could not read the selected time collection", error)
                emit(LumaResult.Err(LumaError.UNKNOWN))
            }
    }.collectAsStateWithLifecycle(initialValue = null)
    val photos = (state as? LumaResult.Ok)?.value.orEmpty()
    // 从全量合集中匹配当前 momentKey；若照片已被删空则 unavailable 为 true
    val moment = remember(photos, zone, momentKey) {
        groupTimeMoments(photos, zone).firstOrNull { it.key == momentKey }
    }
    val label = moment?.let { formatMomentLabel(it, zone, formats) }
    val unavailable = state is LumaResult.Ok && moment == null

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize().background(palette.background).statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                LumaIconButton(
                    LumaIcon.Back,
                    stringResource(UiR.string.action_back),
                    onBack,
                    background = palette.card,
                    tint = palette.ink,
                )
                Text(
                    label ?: stringResource(R.string.moments_title),
                    style = LumaType.PageTitle.copy(fontSize = 25.sp, fontWeight = FontWeight.Black),
                    color = palette.ink,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }

        when {
            state == null -> item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = palette.accent)
                }
            }
            state is LumaResult.Err -> item(span = { GridItemSpan(maxLineSpan) }) {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(stringResource(R.string.moments_error), style = LumaType.Body, color = palette.mute)
                    Text(
                        stringResource(R.string.moments_retry),
                        style = LumaType.Button,
                        color = palette.accent,
                        modifier = Modifier.clickable(role = Role.Button) { retryToken++ }.padding(8.dp),
                    )
                }
            }
            unavailable -> item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    stringResource(R.string.moments_unavailable),
                    style = LumaType.Body,
                    color = palette.mute,
                    modifier = Modifier.padding(vertical = 18.dp),
                )
            }
            moment != null -> items(moment.photos, key = { it.asset.id }) { photo ->
                val description = stringResource(
                    R.string.moments_open_photo,
                    photoTimes.format(Instant.ofEpochMilli(photo.sourceTime)),
                )
                MomentDetailPhoto(
                    graph = graph,
                    photo = photo,
                    description = description,
                    onClick = { onOpenPhoto(photo.photoSetId, photo.asset.id) },
                )
            }
        }
    }
}

/** 合集详情页中的单张照片网格缩略图。 */
@Composable
private fun MomentDetailPhoto(
    graph: LumaGraph,
    photo: PhotoTimelineEntry,
    description: String,
    onClick: () -> Unit,
) {
    val palette = LocalLumaPalette.current
    val file = remember(graph.store, photo.asset.id, photo.asset.thumbnailPath, photo.asset.storagePath) {
        graph.store.resolve(photo.asset.thumbnailPath ?: photo.asset.storagePath)
    }
    Box(
        Modifier.fillMaxWidth().aspectRatio(1f).clip(LumaShapes.WorkCover)
            .background(palette.card)
            .semantics { contentDescription = description }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        LumaIconGlyph(LumaIcon.Photo, palette.mute, size = 28.dp)
        LocalMedia(file, Modifier.fillMaxSize())
    }
}
