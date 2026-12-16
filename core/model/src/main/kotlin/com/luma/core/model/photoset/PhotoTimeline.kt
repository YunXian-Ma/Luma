package com.luma.core.model.photoset

import com.luma.core.model.media.MediaAsset
import com.luma.core.model.media.MediaKind
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/**
 * 照片时间线中的单条记录，关联媒体资产、所属 PhotoSet 及排序用的基准时间戳。
 */
data class PhotoTimelineEntry(
    /** 媒体资产实体。 */
    val asset: MediaAsset,
    /** 所属 PhotoSet 的 ID。 */
    val photoSetId: Long,
    /** 用于时间线排序和日期归类的基准时间（UTC 纪元毫秒）。 */
    val sourceTime: Long,
)

/** 时间回忆（Moment）的聚类维度。 */
enum class TimeMomentKind {
    /** 按自然年聚合的年度回忆。 */
    YEAR,
    /** 按周六-周日聚合的周末回忆。 */
    WEEKEND,
    /** 按连拍/短间隔连续拍摄聚合的片段回忆。 */
    CONTINUOUS,
}

/**
 * 按时间维度聚类生成的一组照片回忆片段。
 */
data class TimeMoment(
    /** 聚类唯一键（如 `"year:2026"`、`"weekend:2026-04-04"`、`"continuous:12"`）。 */
    val key: String,
    /** 回忆类型。 */
    val kind: TimeMomentKind,
    /** 该组内最早照片的时间戳（UTC 纪元毫秒）。 */
    val startTime: Long,
    /** 该组内最晚照片的时间戳（UTC 纪元毫秒）。 */
    val endTime: Long,
    /** 组内照片列表（按最新优先排序）。 */
    val photos: List<PhotoTimelineEntry>,
)

// 连续拍摄聚类中相邻两张照片允许的最大时间间隔（2 小时）。
private const val MAX_CONTINUOUS_GAP_MILLIS = 2 * 60 * 60 * 1000L
// 单组连续拍摄聚类允许跨越的最大总时长（12 小时）。
private const val MAX_CONTINUOUS_SPAN_MILLIS = 12 * 60 * 60 * 1000L

/**
 * 将时间线条目按 [zone] 时区下的本地日期分组，组内与组间均保持最新优先。
 */
fun groupPhotosByLocalDate(
    photos: List<PhotoTimelineEntry>,
    zone: ZoneId,
): Map<LocalDate, List<PhotoTimelineEntry>> =
    photos.sortedWith(photoNewestFirst)
        .groupBy { Instant.ofEpochMilli(it.sourceTime).atZone(zone).toLocalDate() }

/**
 * 从照片时间线中提取年度、周末与连续拍摄三类 [TimeMoment]，按类型顺序与结束时间倒序返回。
 */
fun groupTimeMoments(
    photos: List<PhotoTimelineEntry>,
    zone: ZoneId,
): List<TimeMoment> {
    val annual = photos.groupBy { localDate(it, zone).year }
        .map { (year, entries) -> moment("year:$year", TimeMomentKind.YEAR, entries) }
    val weekends = photos.asSequence()
        .filter {
            val dayOfWeek = localDate(it, zone).dayOfWeek
            dayOfWeek == DayOfWeek.SATURDAY || dayOfWeek == DayOfWeek.SUNDAY
        }
        .groupBy { localDate(it, zone).with(TemporalAdjusters.previousOrSame(DayOfWeek.SATURDAY)) }
        .map { (saturday, entries) -> moment("weekend:$saturday", TimeMomentKind.WEEKEND, entries) }
    val continuous = continuousGroups(photos)
        .map { entries -> moment("continuous:${entries.minWith(photoOldestFirst).asset.id}", TimeMomentKind.CONTINUOUS, entries) }

    return (annual + weekends + continuous).sortedWith(
        compareBy<TimeMoment> { it.kind.ordinal }
            .thenByDescending { it.endTime }
            .thenBy { it.key },
    )
}

// 仅对静态图片按时间正序扫描，将满足间隔与总跨度上限且不少于 2 张的连拍聚为一组。
private fun continuousGroups(photos: List<PhotoTimelineEntry>): List<List<PhotoTimelineEntry>> {
    val candidates = photos.asSequence()
        .filter {
            it.asset.kind == MediaKind.IMAGE
        }
        .sortedWith(photoOldestFirst)
        .toList()
    val groups = mutableListOf<List<PhotoTimelineEntry>>()
    var current = mutableListOf<PhotoTimelineEntry>()

    for (photo in candidates) {
        val first = current.firstOrNull()
        val previous = current.lastOrNull()
        if (first != null && previous != null &&
            (photo.sourceTime - previous.sourceTime > MAX_CONTINUOUS_GAP_MILLIS ||
                photo.sourceTime - first.sourceTime > MAX_CONTINUOUS_SPAN_MILLIS)
        ) {
            if (current.size >= 2) groups += current
            current = mutableListOf()
        }
        current += photo
    }

    if (current.size >= 2) groups += current
    return groups
}

// 由已分组的条目构造 TimeMoment，确保内部 photos 按最新优先排序。
private fun moment(
    key: String,
    kind: TimeMomentKind,
    entries: List<PhotoTimelineEntry>,
): TimeMoment {
    val newestFirst = entries.sortedWith(photoNewestFirst)
    return TimeMoment(
        key = key,
        kind = kind,
        startTime = entries.minOf { it.sourceTime },
        endTime = entries.maxOf { it.sourceTime },
        photos = newestFirst,
    )
}

private fun localDate(entry: PhotoTimelineEntry, zone: ZoneId): LocalDate =
    Instant.ofEpochMilli(entry.sourceTime).atZone(zone).toLocalDate()

private val photoNewestFirst =
    compareByDescending<PhotoTimelineEntry> { it.sourceTime }.thenByDescending { it.asset.id }

private val photoOldestFirst =
    compareBy<PhotoTimelineEntry> { it.sourceTime }.thenBy { it.asset.id }
