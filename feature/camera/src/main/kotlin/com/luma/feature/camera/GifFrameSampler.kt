package com.luma.feature.camera

import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy

/**
 * Collects live camera frames for the GIF camera. Frames come straight from CameraX image analysis,
 * which is far faster than screenshotting the preview or decoding the recorded video, and each one
 * is stamped with the real time it was taken so the GIF plays back at the speed it was shot.
 */
internal class GifFrameSampler(private val maxSide: Int, private val intervalMs: Long) : ImageAnalysis.Analyzer {
    class Clip(val frames: List<Bitmap>, val delaysMs: List<Int>)

    private val frames = mutableListOf<Bitmap>()
    private val stamps = mutableListOf<Long>()
    private var startedAt = 0L

    @Volatile
    private var open = false

    fun start() = synchronized(this) {
        frames.clear()
        stamps.clear()
        startedAt = SystemClock.elapsedRealtime()
        open = true
    }

    /** Ends sampling and hands over the frames with the delay each one is shown for. */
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
