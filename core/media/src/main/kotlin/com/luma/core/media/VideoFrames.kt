package com.luma.core.media

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import java.io.File

object VideoFrames {
    data class Info(val durationMs: Long, val width: Int, val height: Int)

    fun info(file: File): Info {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(file.absolutePath)
            fun meta(k: Int) = r.extractMetadata(k)?.toLongOrNull() ?: 0L
            return Info(
                meta(MediaMetadataRetriever.METADATA_KEY_DURATION),
                meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH).toInt(),
                meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT).toInt(),
            )
        } finally {
            r.release()
        }
    }

    /** Extracts the nearest frame for each timestamp (milliseconds). Missing frames are skipped. */
    fun extract(file: File, timesMs: List<Long>, maxSide: Int = 1080): List<Bitmap> {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(file.absolutePath)
            return timesMs.mapNotNull { t ->
                val raw = r.getFrameAtTime(t * 1000, MediaMetadataRetriever.OPTION_CLOSEST) ?: return@mapNotNull null
                val scale = maxSide.toFloat() / maxOf(raw.width, raw.height)
                if (scale >= 1f) raw else Bitmap.createScaledBitmap(raw, (raw.width * scale).toInt(), (raw.height * scale).toInt(), true)
            }
        } finally {
            r.release()
        }
    }

    /** Evenly spaced timestamps from [startMs] to [endMs] using [intervalMs], capped at [maxCount]. */
    fun intervalTimes(startMs: Long, endMs: Long, intervalMs: Long, maxCount: Int = 60): List<Long> {
        val step = intervalMs.coerceAtLeast(100)
        val out = ArrayList<Long>()
        var t = startMs
        while (t <= endMs && out.size < maxCount) { out += t; t += step }
        return out
    }
}
