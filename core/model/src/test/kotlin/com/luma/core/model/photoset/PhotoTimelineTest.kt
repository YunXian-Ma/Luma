package com.luma.core.model.photoset

import com.luma.core.model.media.MediaAsset
import com.luma.core.model.media.MediaKind
import com.luma.core.model.media.OriginKind
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhotoTimelineTest {
    @Test
    fun photosAreGroupedNewestFirstByLocalDateAndAssetId() {
        val sameTime = "2026-03-01T10:00:00Z"
        val photos = listOf(
            entry(3, "2026-02-28T10:00:00Z"),
            entry(7, sameTime),
            entry(8, sameTime),
        )

        val days = groupPhotosByLocalDate(photos, ZoneId.of("UTC"))

        assertEquals(
            listOf(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 2, 28)),
            days.keys.toList(),
        )
        assertEquals(listOf(8L, 7L), days.getValue(LocalDate.of(2026, 3, 1)).map { it.asset.id })
    }

    @Test
    fun photosUseTheRequestedZoneAroundLocalMidnight() {
        val photos = listOf(
            entry(1, "2026-03-01T07:55:00Z"),
            entry(2, "2026-03-01T08:02:00Z"),
        )

        val days = groupPhotosByLocalDate(photos, ZoneId.of("America/Los_Angeles"))

        assertEquals(
            listOf(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 2, 28)),
            days.keys.toList(),
        )
        assertEquals(2L, days.getValue(LocalDate.of(2026, 3, 1)).single().asset.id)
        assertEquals(1L, days.getValue(LocalDate.of(2026, 2, 28)).single().asset.id)
    }

    @Test
    fun annualMomentsUseLocalYearAndSortNewestFirst() {
        val moments = groupTimeMoments(
            listOf(
                entry(1, "2025-12-31T23:59:00Z"),
                entry(2, "2026-01-01T00:01:00Z"),
            ),
            ZoneId.of("UTC"),
        ).filter { it.kind == TimeMomentKind.YEAR }

        assertEquals(listOf("year:2026", "year:2025"), moments.map { it.key })
        assertEquals(Instant.parse("2025-12-31T23:59:00Z").toEpochMilli(), moments.last().startTime)
    }

    @Test
    fun saturdayAndSundayBelongToOneWeekendButFridayAndMondayDoNot() {
        val moments = groupTimeMoments(
            listOf(
                entry(1, "2026-03-06T23:00:00Z"),
                entry(2, "2026-03-07T12:00:00Z"),
                entry(3, "2026-03-08T12:00:00Z"),
                entry(4, "2026-03-09T01:00:00Z"),
            ),
            ZoneId.of("UTC"),
        ).filter { it.kind == TimeMomentKind.WEEKEND }

        assertEquals(listOf("weekend:2026-03-07"), moments.map { it.key })
        assertEquals(setOf(2L, 3L), moments.single().photos.map { it.asset.id }.toSet())
    }

    @Test
    fun importedImagesUseCreationTimeForAllMomentGrouping() {
        val imported = listOf(
            entry(1, "2026-03-07T10:00:00Z", origin = OriginKind.PICKER),
            entry(2, "2026-03-07T11:00:00Z", origin = OriginKind.PICKER),
        )

        val moments = groupTimeMoments(imported, ZoneId.of("UTC"))

        assertEquals(listOf(2L, 1L), moments.single { it.kind == TimeMomentKind.YEAR }.photos.map { it.asset.id })
        assertEquals(listOf(2L, 1L), moments.single { it.kind == TimeMomentKind.WEEKEND }.photos.map { it.asset.id })
        assertEquals(listOf(2L, 1L), moments.single { it.kind == TimeMomentKind.CONTINUOUS }.photos.map { it.asset.id })
        assertNull(imported.first().asset.capturedAt)
        assertEquals(imported.first().asset.createdAt, imported.first().sourceTime)
    }

    @Test
    fun aSingleCameraPhotoDoesNotCreateAContinuousMoment() {
        val moments = groupTimeMoments(
            listOf(entry(1, "2026-06-02T10:00:00Z")),
            ZoneId.of("UTC"),
        )

        assertNull(moments.firstOrNull { it.kind == TimeMomentKind.CONTINUOUS })
    }

    @Test
    fun continuousMomentsIncludeAnExactTwoHourGapAndSplitBeyondIt() {
        val exact = groupTimeMoments(
            listOf(
                entry(1, "2026-06-02T10:00:00Z"),
                entry(2, "2026-06-02T12:00:00Z"),
            ),
            ZoneId.of("UTC"),
        ).filter { it.kind == TimeMomentKind.CONTINUOUS }
        val over = groupTimeMoments(
            listOf(
                entry(1, "2026-06-02T10:00:00Z"),
                entry(2, "2026-06-02T12:00:00.001Z"),
            ),
            ZoneId.of("UTC"),
        ).filter { it.kind == TimeMomentKind.CONTINUOUS }

        assertEquals(1, exact.size)
        assertEquals(2, exact.single().photos.size)
        assertEquals(emptyList<TimeMoment>(), over)
    }

    @Test
    fun continuousMomentsIncludeAnExactTwelveHourSpanAndSplitBeyondIt() {
        val exactTimes = listOf(
            "2026-06-02T00:00:00Z",
            "2026-06-02T02:00:00Z",
            "2026-06-02T04:00:00Z",
            "2026-06-02T06:00:00Z",
            "2026-06-02T08:00:00Z",
            "2026-06-02T10:00:00Z",
            "2026-06-02T12:00:00Z",
        )
        val overLimitTimes = listOf(
            "2026-06-02T00:00:00Z",
            "2026-06-02T02:00:00Z",
            "2026-06-02T04:00:00Z",
            "2026-06-02T06:00:00Z",
            "2026-06-02T08:00:00Z",
            "2026-06-02T10:00:00Z",
            "2026-06-02T11:00:00Z",
            "2026-06-02T12:00:00.001Z",
        )

        val exact = groupTimeMoments(
            exactTimes.mapIndexed { index, time -> entry(index + 1L, time) },
            ZoneId.of("UTC"),
        ).filter { it.kind == TimeMomentKind.CONTINUOUS }
        val over = groupTimeMoments(
            overLimitTimes.mapIndexed { index, time -> entry(index + 1L, time) },
            ZoneId.of("UTC"),
        ).filter { it.kind == TimeMomentKind.CONTINUOUS }

        assertEquals(1, exact.size)
        assertEquals(7, exact.single().photos.size)
        assertEquals(1, over.size)
        assertEquals((1L..7L).toList(), over.single().photos.map { it.asset.id }.sorted())
    }

    @Test
    fun continuousMomentsCanCrossLocalMidnight() {
        val moments = groupTimeMoments(
            listOf(
                entry(1, "2026-12-31T23:30:00Z"),
                entry(2, "2027-01-01T00:15:00Z"),
            ),
            ZoneId.of("UTC"),
        ).filter { it.kind == TimeMomentKind.CONTINUOUS }

        assertEquals(1, moments.size)
        assertEquals(setOf(1L, 2L), moments.single().photos.map { it.asset.id }.toSet())
    }

    @Test
    fun nonImageOrNonCameraAssetsDoNotCreateContinuousMoments() {
        val photos = listOf(
            entry(1, "2026-06-02T10:00:00Z", kind = MediaKind.VIDEO),
            entry(2, "2026-06-02T11:00:00Z", origin = OriginKind.GENERATED),
        )

        val moments = groupTimeMoments(photos, ZoneId.of("UTC"))

        assertNull(moments.firstOrNull { it.kind == TimeMomentKind.CONTINUOUS })
    }

    @Test
    fun latestGeneratedImagesCanAppearInContinuousMoments() {
        val moments = groupTimeMoments(
            listOf(
                entry(10, "2026-06-02T10:00:00Z", origin = OriginKind.GENERATED),
                entry(11, "2026-06-02T10:30:00Z", origin = OriginKind.GENERATED),
            ),
            ZoneId.of("UTC"),
        ).filter { it.kind == TimeMomentKind.CONTINUOUS }

        assertEquals(1, moments.size)
        assertEquals(listOf(11L, 10L), moments.single().photos.map { it.asset.id })
    }

    private fun entry(
        id: Long,
        at: String,
        origin: OriginKind = OriginKind.CAMERA,
        kind: MediaKind = MediaKind.IMAGE,
    ): PhotoTimelineEntry {
        val time = Instant.parse(at).toEpochMilli()
        val asset = MediaAsset(
            id = id,
            kind = kind,
            origin = origin,
            storagePath = "$id.jpg",
            thumbnailPath = null,
            mimeType = when (kind) {
                MediaKind.IMAGE -> "image/jpeg"
                MediaKind.VIDEO -> "video/mp4"
                MediaKind.GIF -> "image/gif"
            },
            widthPx = 1,
            heightPx = 1,
            durationMs = null,
            fileSizeBytes = 1,
            capturedAt = time.takeIf { origin == OriginKind.CAMERA },
            createdAt = time,
            photoSetId = id,
        )
        return PhotoTimelineEntry(asset = asset, photoSetId = id, sourceTime = time)
    }
}
