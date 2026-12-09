package com.luma.core.media

import android.graphics.Bitmap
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

    /**
     * 按时间戳列表（毫秒）抽取最接近的帧。若解码器拒绝精确 seek，则退回至最近关键帧；
     * 若关键帧也获取失败，则复制上一帧补位，保证输出帧数与时间戳一一对应且播放节奏均匀。
     */
    fun extract(file: File, timesMs: List<Long>, maxSide: Int = 1080): List<Bitmap> {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(file.absolutePath)
            val frames = ArrayList<Bitmap>(timesMs.size)
            for (t in timesMs) {
                val raw = r.getFrameAtTime(t * 1000, MediaMetadataRetriever.OPTION_CLOSEST)
                    ?: r.getFrameAtTime(t * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (raw == null) {
                    frames.lastOrNull()?.let { frames += it.copy(it.config ?: Bitmap.Config.ARGB_8888, false) }
                    continue
                }
                val scale = maxSide.toFloat() / maxOf(raw.width, raw.height)
                frames += if (scale >= 1f) raw else Bitmap.createScaledBitmap(raw, (raw.width * scale).toInt(), (raw.height * scale).toInt(), true)
            }
            return frames
        } finally {
            r.release()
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
