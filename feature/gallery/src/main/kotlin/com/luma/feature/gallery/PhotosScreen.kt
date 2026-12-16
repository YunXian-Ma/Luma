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
import androidx.compose.ui.res.pluralStringResource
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
import com.luma.core.designsystem.LumaIconGlyph
import com.luma.core.designsystem.LumaIconButton
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.model.photoset.PhotoTimelineEntry
import com.luma.core.model.photoset.groupPhotosByLocalDate
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import com.luma.core.ui.R as UiR

/**
 * 原片时间线页面：按本地日期分组展示所有原始照片缩略图网格，支持加载失败重试及点击跳转到对应照片集。
 */
@Composable
fun PhotosScreen(
    graph: LumaGraph,
    onBack: () -> Unit,
    onOpenPhoto: (setId: Long, assetId: Long) -> Unit,
) {
    val palette = LocalLumaPalette.current
    val zone = ZoneId.systemDefault()
    val locale = LocalConfiguration.current.locales[0]
    val dates = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    val dateTimes = remember(locale, zone) {
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM).withLocale(locale).withZone(zone)
    }
    // 递增 retryToken 触发 remember 重新订阅 Flow，实现失败重试
    var retryToken by remember(graph) { mutableIntStateOf(0) }
    val state by remember(graph, retryToken) {
        graph.media.observeOriginalPhotos()
            .map<List<PhotoTimelineEntry>, LumaResult<List<PhotoTimelineEntry>>> { LumaResult.Ok(it) }
            .catch { error ->
                Log.e("LumaPhotos", "Could not read original photos", error)
                emit(LumaResult.Err(LumaError.UNKNOWN))
            }
    }.collectAsStateWithLifecycle(initialValue = null)
    val photos = (state as? LumaResult.Ok)?.value.orEmpty()
    // 按本地日期聚合照片，用于渲染按天分组的网格列表
    val days = remember(photos, zone) { groupPhotosByLocalDate(photos, zone) }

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
                    stringResource(R.string.photos_title),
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
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(stringResource(R.string.photos_error), style = LumaType.Body, color = palette.mute)
                    Text(
                        stringResource(R.string.photos_retry),
                        style = LumaType.Button,
                        color = palette.accent,
                        modifier = Modifier.clickable(role = Role.Button) { retryToken++ }.padding(8.dp),
                    )
                }
            }
            state is LumaResult.Ok && photos.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    stringResource(R.string.photos_empty),
                    style = LumaType.Body,
                    color = palette.mute,
                    modifier = Modifier.padding(vertical = 18.dp),
                )
            }
            else -> days.forEach { (day, dayPhotos) ->
                item(key = "day-$day", span = { GridItemSpan(maxLineSpan) }) {
                    PhotoDayHeader(day = day, count = dayPhotos.size, dates = dates)
                }
                items(dayPhotos, key = { it.asset.id }) { photo ->
                    PhotoThumbnail(
                        graph = graph,
                        photo = photo,
                        description = dateTimes.format(Instant.ofEpochMilli(photo.sourceTime)),
                        onClick = { onOpenPhoto(photo.photoSetId, photo.asset.id) },
                    )
                }
            }
        }
    }
}

/** 单日照片分组的标题栏，显示格式化日期与当日照片数量。 */
@Composable
private fun PhotoDayHeader(day: LocalDate, count: Int, dates: DateTimeFormatter) {
    val palette = LocalLumaPalette.current
    Column(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp)) {
        Text(dates.format(day), style = LumaType.Section, color = palette.ink)
        Text(
            pluralStringResource(R.plurals.photos_day_count, count, count),
            style = LumaType.Caption,
            color = palette.mute,
        )
    }
}

/** 原片时间线中的单个方形缩略图单元，优先加载缩略图路径并在未就绪时展示占位图标。 */
@Composable
private fun PhotoThumbnail(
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
