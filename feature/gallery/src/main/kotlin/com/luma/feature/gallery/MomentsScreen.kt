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
import com.luma.core.designsystem.LocalBottomBarInset
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.glass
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

/**
 * 时光合集（Moments）主页面：自动将照片按“年度”、“周末”与“连续拍摄时段”聚类展示，点击卡片可进入对应合集详情。
 */
@Composable
fun MomentsScreen(
    graph: LumaGraph,
    onOpenMoment: (key: String) -> Unit,
) {
    val palette = LocalLumaPalette.current
    val zone = ZoneId.systemDefault()
    val locale = LocalConfiguration.current.locales[0]
    val formats = remember(locale, zone) { momentDateFormats(locale, zone) }
    var retryToken by remember(graph) { mutableIntStateOf(0) }
    val state by remember(graph, retryToken) {
        graph.media.observeMomentPhotos()
            .map<List<PhotoTimelineEntry>, LumaResult<List<PhotoTimelineEntry>>> { LumaResult.Ok(it) }
            .catch { error ->
                Log.e("LumaMoments", "Could not read time collections", error)
                emit(LumaResult.Err(LumaError.UNKNOWN))
            }
    }.collectAsStateWithLifecycle(initialValue = null)
    val photos = (state as? LumaResult.Ok)?.value.orEmpty()
    // 根据本地时区将照片聚合成年度、周末与连续时段三类时光合集
    val moments = remember(photos, zone) { groupTimeMoments(photos, zone) }
    val years = moments.filter { it.kind == TimeMomentKind.YEAR }
    val weekends = moments.filter { it.kind == TimeMomentKind.WEEKEND }
    val continuous = moments.filter { it.kind == TimeMomentKind.CONTINUOUS }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 16.dp + LocalBottomBarInset.current),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.moments_title),
                    style = LumaType.PageTitle.copy(fontSize = 22.sp, fontWeight = FontWeight.ExtraBold),
                    color = palette.ink,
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

/** 时光合集分组小标题。 */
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

/** 数据加载失败时展示的错误提示与重试按钮。 */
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

/** 年度时光合集的大幅横卡，跨两列展示。 */
@Composable
private fun AnnualMomentCard(graph: LumaGraph, moment: TimeMoment, label: String, onClick: () -> Unit) {
    val palette = LocalLumaPalette.current
    val count = pluralStringResource(R.plurals.moments_photo_count, moment.photos.size, moment.photos.size)
    val description = stringResource(R.string.moments_open_event, label, count)
    Column(
        Modifier.fillMaxWidth().glass(LumaShapes.WorkCover, elevation = 4.dp)
            .semantics { contentDescription = description }
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        MomentCover(graph, moment.photos.first(), Modifier.fillMaxWidth().aspectRatio(1.75f))
        MomentCardLabel(label, count, Modifier.padding(horizontal = 14.dp, vertical = 12.dp))
    }
}

/** 周末时光合集的双列卡片。 */
@Composable
private fun WeekendMomentCard(graph: LumaGraph, moment: TimeMoment, label: String, onClick: () -> Unit) {
    val palette = LocalLumaPalette.current
    val count = pluralStringResource(R.plurals.moments_photo_count, moment.photos.size, moment.photos.size)
    val description = stringResource(R.string.moments_open_event, label, count)
    Column(
        Modifier.fillMaxWidth().glass(LumaShapes.WorkCover, elevation = 4.dp)
            .semantics { contentDescription = description }
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        MomentCover(graph, moment.photos.first(), Modifier.fillMaxWidth().aspectRatio(1.2f))
        MomentCardLabel(label, count, Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
    }
}

/** 连续拍摄时段合集卡片，左侧展示最多 3 张横向预览图，右侧显示时段标题与数量。 */
@Composable
private fun ContinuousMomentCard(graph: LumaGraph, moment: TimeMoment, label: String, onClick: () -> Unit) {
    val palette = LocalLumaPalette.current
    val count = pluralStringResource(R.plurals.moments_photo_count, moment.photos.size, moment.photos.size)
    val description = stringResource(R.string.moments_open_event, label, count)
    Row(
        Modifier.fillMaxWidth().glass(LumaShapes.WorkCover, elevation = 4.dp)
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

/** 合集卡片底部的标题与照片数量标签。 */
@Composable
private fun MomentCardLabel(label: String, count: String, modifier: Modifier = Modifier) {
    val palette = LocalLumaPalette.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = LumaType.Body.copy(fontWeight = FontWeight.SemiBold), color = palette.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(count, style = LumaType.Caption, color = palette.mute)
    }
}

/** 合集封面图容器，带有默认图片占位符。 */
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

/** 时光合集页面共用的本地化日期与时间格式化器集合。 */
internal data class MomentDateFormats(
    val dates: DateTimeFormatter,
    val times: DateTimeFormatter,
    val dateTimes: DateTimeFormatter,
    val years: DateTimeFormatter,
)

/** 根据当前区域设置与时区创建 [MomentDateFormats]。 */
internal fun momentDateFormats(locale: Locale, zone: ZoneId) = MomentDateFormats(
    dates = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale),
    times = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).withZone(zone),
    dateTimes = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM).withLocale(locale).withZone(zone),
    years = DateTimeFormatter.ofPattern("yyyy").withLocale(locale).withZone(zone),
)

/** 按合集类型（年度/周末/连续时段）生成对应的本地化展示标题。 */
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
