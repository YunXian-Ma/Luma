package com.luma.core.media

import android.graphics.Bitmap
import android.os.Build
import android.media.MediaMetadataRetriever
import java.io.File

/** 视频元信息读取与按时间轴抽帧工具。 */
object VideoFrames {
    /** 视频基础元数据：时长（毫秒）与宽高像素。 */
    data class Info(val durationMs: Long, val width: Int, val height: Int)

    /** 读取视频文件的时长与分辨率信息。 */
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

    fun firstFrame(file: File, maxSide: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            return retriever.frame(0, retriever.decodeSize(maxSide))
        } finally {
            retriever.release()
        }
    }

    /** The callback borrows the frame until it returns. Missing frames repeat the last decoded frame. */
    suspend fun forEachFrame(file: File, timesMs: List<Long>, maxSide: Int, consume: suspend (Bitmap) -> Unit) {
        val retriever = MediaMetadataRetriever()
        var last: Bitmap? = null
        try {
            retriever.setDataSource(file.absolutePath)
            val side = retriever.decodeSize(maxSide)
            for (time in timesMs) {
                val next = retriever.frame(time, side)
                if (next != null) {
                    last?.recycle()
                    last = next
                }
                last?.let { consume(it) }
            }
        } finally {
            last?.recycle()
            retriever.release()
        }
    }

    private fun MediaMetadataRetriever.decodeSize(maxSide: Int): Int {
        val width = extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
        val height = extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
        return minOf(maxOf(width, height).takeIf { it > 0 } ?: maxSide, maxSide).coerceAtLeast(1)
    }

    private fun MediaMetadataRetriever.frame(timeMs: Long, side: Int): Bitmap? {
        val us = timeMs * 1000
        if (Build.VERSION.SDK_INT >= 27) {
            return getScaledFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST, side, side)
                ?: getScaledFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, side, side)
        }
        val raw = getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST)
            ?: getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: return null
        val scale = side.toFloat() / maxOf(raw.width, raw.height)
        if (scale >= 1f) return raw
        return try {
            Bitmap.createScaledBitmap(raw, (raw.width * scale).toInt().coerceAtLeast(1), (raw.height * scale).toInt().coerceAtLeast(1), true)
        } finally {
            raw.recycle()
        }
    }

    /** 按固定步长 [intervalMs] 在 `[startMs, endMs]` 区间生成均匀分布的时间戳，最多不超过 [maxCount] 帧。 */
    fun intervalTimes(startMs: Long, endMs: Long, intervalMs: Long, maxCount: Int = 60): List<Long> {
        val step = intervalMs.coerceAtLeast(100)
        val out = ArrayList<Long>()
        var t = startMs
        while (t <= endMs && out.size < maxCount) { out += t; t += step }
        return out
    }
}
