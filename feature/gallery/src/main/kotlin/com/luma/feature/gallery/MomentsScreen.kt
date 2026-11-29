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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.luma.core.model.photoset.TimeMomentKind
import com.luma.core.model.photoset.groupTimeMoments
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import com.luma.core.ui.R as UiR

@Composable
fun MomentsScreen(
    graph: LumaGraph,
    onBack: () -> Unit,
    onOpenMoment: (key: String) -> Unit,
) {
    val palette = LocalLumaPalette.current
    val zone = ZoneId.systemDefault()
    val locale = LocalConfiguration.current.locales[0]
    val formats = remember(locale, zone) { momentDateFormats(locale, zone) }
    var retryToken by remember(graph) { mutableIntStateOf(0) }
    val state by remember(graph, retryToken) {
        graph.media.observeOriginalPhotos()
            .map<List<PhotoTimelineEntry>, LumaResult<List<PhotoTimelineEntry>>> { LumaResult.Ok(it) }
            .catch { error ->
                Log.e("LumaMoments", "Could not read time collections", error)
                emit(LumaResult.Err(LumaError.UNKNOWN))
            }
    }.collectAsStateWithLifecycle(initialValue = null)
    val photos = (state as? LumaResult.Ok)?.value.orEmpty()
    val moments = remember(photos, zone) { groupTimeMoments(photos, zone) }
    val years = moments.filter { it.kind == TimeMomentKind.YEAR }
    val weekends = moments.filter { it.kind == TimeMomentKind.WEEKEND }
    val continuous = moments.filter { it.kind == TimeMomentKind.CONTINUOUS }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize().background(palette.background).statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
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
                    stringResource(R.string.moments_title),
                    style = LumaType.PageTitle.copy(fontSize = 28.sp, fontWeight = FontWeight.Black),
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
                RetryMessage(
                    message = stringResource(R.string.moments_error),
                    retry = { retryToken++ },
                )
            }
            moments.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    stringResource(R.string.moments_empty),
                    style = LumaType.Body,
                    color = palette.mute,
                    modifier = Modifier.padding(vertical = 18.dp),
                )
            }
            else -> {
                if (years.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) { MomentSectionTitle(R.string.moments_years) }
                    items(years, key = TimeMoment::key, span = { GridItemSpan(maxLineSpan) }) { moment ->
                        val label = formatMomentLabel(moment, zone, formats)
                        AnnualMomentCard(graph, moment, label, onClick = { onOpenMoment(moment.key) })
                    }
                }
                if (weekends.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) { MomentSectionTitle(R.string.moments_weekends) }
                    items(weekends, key = TimeMoment::key) { moment ->
                        val label = formatMomentLabel(moment, zone, formats)
                        WeekendMomentCard(graph, moment, label, onClick = { onOpenMoment(moment.key) })
                    }
                }
                if (continuous.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) { MomentSectionTitle(R.string.moments_continuous) }
                    items(continuous, key = TimeMoment::key, span = { GridItemSpan(maxLineSpan) }) { moment ->
                        val label = formatMomentLabel(moment, zone, formats)
                        ContinuousMomentCard(graph, moment, label, onClick = { onOpenMoment(moment.key) })
                    }
                }
            }
        }
    }
}

@Composable
private fun MomentSectionTitle(title: Int) {
    val palette = LocalLumaPalette.current
    Text(
        stringResource(title),
        style = LumaType.Section,
        color = palette.ink,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun RetryMessage(message: String, retry: () -> Unit) {
    val palette = LocalLumaPalette.current
    Column(
        Modifier.fillMaxWidth().padding(vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(message, style = LumaType.Body, color = palette.mute)
        Text(
            stringResource(R.string.moments_retry),
            style = LumaType.Button,
            color = palette.accent,
            modifier = Modifier.clickable(role = Role.Button, onClick = retry).padding(8.dp),
        )
    }
}

@Composable
private fun AnnualMomentCard(graph: LumaGraph, moment: TimeMoment, label: String, onClick: () -> Unit) {
    val palette = LocalLumaPalette.current
    val count = pluralStringResource(R.plurals.moments_photo_count, moment.photos.size, moment.photos.size)
    val description = stringResource(R.string.moments_open_event, label, count)
    Column(
        Modifier.fillMaxWidth().clip(LumaShapes.WorkCover).background(palette.card)
            .semantics { contentDescription = description }
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        MomentCover(graph, moment.photos.first(), Modifier.fillMaxWidth().aspectRatio(1.75f))
        MomentCardLabel(label, count, Modifier.padding(horizontal = 14.dp, vertical = 12.dp))
    }
}

@Composable
private fun WeekendMomentCard(graph: LumaGraph, moment: TimeMoment, label: String, onClick: () -> Unit) {
    val palette = LocalLumaPalette.current
    val count = pluralStringResource(R.plurals.moments_photo_count, moment.photos.size, moment.photos.size)
    val description = stringResource(R.string.moments_open_event, label, count)
    Column(
        Modifier.fillMaxWidth().clip(LumaShapes.WorkCover).background(palette.card)
            .semantics { contentDescription = description }
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        MomentCover(graph, moment.photos.first(), Modifier.fillMaxWidth().aspectRatio(1.2f))
        MomentCardLabel(label, count, Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
    }
}

@Composable
private fun ContinuousMomentCard(graph: LumaGraph, moment: TimeMoment, label: String, onClick: () -> Unit) {
    val palette = LocalLumaPalette.current
    val count = pluralStringResource(R.plurals.moments_photo_count, moment.photos.size, moment.photos.size)
    val description = stringResource(R.string.moments_open_event, label, count)
    Row(
        Modifier.fillMaxWidth().clip(LumaShapes.WorkCover).background(palette.card)
            .semantics { contentDescription = description }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            Modifier.width(112.dp).height(72.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            moment.photos.take(3).forEach { photo ->
                MomentCover(graph, photo, Modifier.weight(1f).fillMaxHeight().clip(LumaShapes.WorkCover))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = LumaType.Body.copy(fontWeight = FontWeight.SemiBold), color = palette.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(count, style = LumaType.Caption, color = palette.mute)
        }
    }
}

@Composable
private fun MomentCardLabel(label: String, count: String, modifier: Modifier = Modifier) {
    val palette = LocalLumaPalette.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = LumaType.Body.copy(fontWeight = FontWeight.SemiBold), color = palette.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(count, style = LumaType.Caption, color = palette.mute)
    }
}

@Composable
internal fun MomentCover(graph: LumaGraph, photo: PhotoTimelineEntry, modifier: Modifier = Modifier) {
    val palette = LocalLumaPalette.current
    val file = remember(graph.store, photo.asset.id, photo.asset.thumbnailPath, photo.asset.storagePath) {
        graph.store.resolve(photo.asset.thumbnailPath ?: photo.asset.storagePath)
    }
    Box(modifier.background(palette.card), contentAlignment = Alignment.Center) {
        LumaIconGlyph(LumaIcon.Photo, palette.mute, size = 28.dp)
        LocalMedia(file, Modifier.fillMaxSize())
    }
}

internal data class MomentDateFormats(
    val dates: DateTimeFormatter,
    val times: DateTimeFormatter,
    val dateTimes: DateTimeFormatter,
    val years: DateTimeFormatter,
)

internal fun momentDateFormats(locale: Locale, zone: ZoneId) = MomentDateFormats(
    dates = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale),
    times = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).withZone(zone),
    dateTimes = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM).withLocale(locale).withZone(zone),
    years = DateTimeFormatter.ofPattern("yyyy").withLocale(locale).withZone(zone),
)

internal fun formatMomentLabel(moment: TimeMoment, zone: ZoneId, formats: MomentDateFormats): String {
    val start = Instant.ofEpochMilli(moment.startTime).atZone(zone)
    val end = Instant.ofEpochMilli(moment.endTime).atZone(zone)
    return when (moment.kind) {
        TimeMomentKind.YEAR -> formats.years.format(Instant.ofEpochMilli(moment.startTime))
        TimeMomentKind.WEEKEND -> formats.dates.format(LocalDate.parse(moment.key.substringAfter(':')))
        TimeMomentKind.CONTINUOUS -> if (start.toLocalDate() == end.toLocalDate()) {
            "${formats.dates.format(start)} · ${formats.times.format(start)} - ${formats.times.format(end)}"
        } else {
            "${formats.dateTimes.format(start)} - ${formats.dateTimes.format(end)}"
        }
    }
}
