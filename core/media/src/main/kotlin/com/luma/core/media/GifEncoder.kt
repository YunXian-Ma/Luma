package com.luma.core.media

import android.graphics.Bitmap
import com.squareup.gifencoder.ImageOptions
import java.io.BufferedOutputStream
import java.io.File
import java.util.concurrent.TimeUnit
import com.squareup.gifencoder.GifEncoder as SquareGifEncoder

/**
 * 使用 Square gifencoder 将多帧位图编码为动态 GIF 写入 [file]：每帧独立生成 256 色中位切分调色板并应用
 * Floyd-Steinberg 抖动，以保持渐变与肤色自然平滑（自定义高速量化与抖动实现见 `FastGifPalette.kt`）。
 * 所有帧尺寸须为 [width] x [height]，不符时会自动缩放。编码属于 CPU 密集型操作，请在后台线程调用。
 */
class GifEncoder(file: File, private val width: Int, private val height: Int, loop: Boolean) : java.io.Closeable {
    private val out = BufferedOutputStream(file.outputStream())
    // 循环次数 0 表示无限循环；该库无法省略循环扩展头以实现纯单次播放，故非循环模式设为播放 2 次（repeat=1）
    private val encoder = SquareGifEncoder(out, width, height, if (loop) 0 else 1)
    private val pixels = IntArray(width * height)
    private val quantizer = HistogramQuantizer()
    private val ditherer = LookupDitherer()

    /** 追加一帧位图并设置帧停留时长 [delayMs]（最小钳位到 20ms）。 */
    fun addFrame(bitmap: Bitmap, delayMs: Int) {
        val sized = if (bitmap.width == width && bitmap.height == height) bitmap else Bitmap.createScaledBitmap(bitmap, width, height, true)
        sized.getPixels(pixels, 0, width, 0, 0, width, height)
        if (sized !== bitmap) sized.recycle()
        // 剥离 Alpha 通道，仅保留 RGB 24 位色值
        for (i in pixels.indices) pixels[i] = pixels[i] and 0xFFFFFF
        val options = ImageOptions()
            .setColorQuantizer(quantizer)
            .setDitherer(ditherer)
            .setDelay(delayMs.coerceAtLeast(MIN_DELAY_MS).toLong(), TimeUnit.MILLISECONDS)
        encoder.addImage(pixels, width, options)
    }

    /** 完成 GIF 尾块写入并关闭输出流。 */
    fun finish() {
        try {
            encoder.finishEncoding()
        } finally {
            out.close()
        }
    }

    override fun close() = out.close()

    private companion object {
        const val MIN_DELAY_MS = 20
    }
}
