package com.luma.core.model.photoset

import com.luma.core.model.media.MediaAsset
import com.luma.core.model.media.MediaKind
import com.luma.core.model.media.OriginKind
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

data class PhotoTimelineEntry(
    val asset: MediaAsset,
    val photoSetId: Long,
    val sourceTime: Long,
)

enum class TimeMomentKind { YEAR, WEEKEND, CONTINUOUS }

data class TimeMoment(
    val key: String,
    val kind: TimeMomentKind,
    val startTime: Long,
    val endTime: Long,
    val photos: List<PhotoTimelineEntry>,
)

private const val MAX_CONTINUOUS_GAP_MILLIS = 2 * 60 * 60 * 1000L
private const val MAX_CONTINUOUS_SPAN_MILLIS = 12 * 60 * 60 * 1000L

fun groupPhotosByLocalDate(
    photos: List<PhotoTimelineEntry>,
    zone: ZoneId,
): Map<LocalDate, List<PhotoTimelineEntry>> =
    photos.sortedWith(photoNewestFirst)
        .groupBy { Instant.ofEpochMilli(it.sourceTime).atZone(zone).toLocalDate() }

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

private fun continuousGroups(photos: List<PhotoTimelineEntry>): List<List<PhotoTimelineEntry>> {
    val candidates = photos.asSequence()
        .filter {
            it.asset.origin == OriginKind.CAMERA &&
                it.asset.kind == MediaKind.IMAGE &&
                it.asset.capturedAt != null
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
