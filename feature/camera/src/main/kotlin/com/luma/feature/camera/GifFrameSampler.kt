package com.luma.feature.camera

import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy

/**
 * GIF 相机的实时帧采样器：
 * 直接从 CameraX `ImageAnalysis` 回调中采集实时帧，比预览截图或录制后再解码视频快得多；
 * 每帧均记录实际拍摄时间戳，从而确保最终生成的 GIF 按真实拍摄节奏回放。
 */
internal class GifFrameSampler(private val maxSide: Int, private val intervalMs: Long) : ImageAnalysis.Analyzer {
    /** 采样结束输出的位图列表及每帧对应的展示时长（毫秒）。 */
    class Clip(val frames: List<Bitmap>, val delaysMs: List<Int>)

    private val frames = mutableListOf<Bitmap>()
    private val stamps = mutableListOf<Long>()
    private var startedAt = 0L

    @Volatile
    private var open = false

    /** 清空缓冲并开启新一轮 GIF 帧采样。 */
    fun start() = synchronized(this) {
        frames.clear()
        stamps.clear()
        startedAt = SystemClock.elapsedRealtime()
        open = true
    }

    /** 结束采样，根据相邻时间戳差值计算帧间隔并移交位图列表。 */
    fun stop(): Clip = synchronized(this) {
        open = false
        val delays = frames.indices.map { i -> if (i < frames.lastIndex) (stamps[i + 1] - stamps[i]).toInt() else intervalMs.toInt() }
        Clip(frames.toList(), delays).also {
            frames.clear()
            stamps.clear()
        }
    }

    override fun analyze(image: ImageProxy) {
        try {
            if (!open) return
            val now = SystemClock.elapsedRealtime() - startedAt
            val last = synchronized(this) { stamps.lastOrNull() }
            // 未达到最小采样间隔时跳过当前帧
            if (last != null && now - last < intervalMs) return
            val raw = image.toBitmap()
            val scale = (maxSide.toFloat() / maxOf(raw.width, raw.height)).coerceAtMost(1f)
            val matrix = Matrix().apply {
                postRotate(image.imageInfo.rotationDegrees.toFloat())
                postScale(scale, scale)
            }
            val frame = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
            if (frame !== raw) raw.recycle()
            synchronized(this) {
                if (open) {
                    frames += frame
                    stamps += now
                } else {
                    frame.recycle()
                }
            }
        } finally {
            image.close()
        }
    }
}
