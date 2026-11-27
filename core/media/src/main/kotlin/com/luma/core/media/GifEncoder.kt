package com.luma.core.media

import android.graphics.Bitmap
import java.io.ByteArrayOutputStream
import java.io.OutputStream

/**
 * Minimal GIF89a writer: uniform 6-6-6 palette (216 colours) and LZW compression.
 * Good enough for short clips; the caller sizes the frames.
 */
class GifEncoder(private val out: OutputStream, private val width: Int, private val height: Int, private val loop: Boolean) {
    private var started = false

    private fun writeHeader() {
        out.write("GIF89a".toByteArray())
        writeShort(width); writeShort(height)
        out.write(0xF7) // global colour table, 256 entries
        out.write(0); out.write(0)
        for (i in 0 until 256) {
            if (i < 216) {
                out.write((i / 36) * 51); out.write(((i / 6) % 6) * 51); out.write((i % 6) * 51)
            } else {
                out.write(0); out.write(0); out.write(0)
            }
        }
        if (loop) {
            out.write(0x21); out.write(0xFF); out.write(11)
            out.write("NETSCAPE2.0".toByteArray())
            out.write(3); out.write(1); writeShort(0); out.write(0)
        }
        started = true
    }

    private fun writeShort(v: Int) {
        out.write(v and 0xFF); out.write((v shr 8) and 0xFF)
    }

    fun addFrame(bitmap: Bitmap, delayMs: Int) {
        if (!started) writeHeader()
        val frame = if (bitmap.width == width && bitmap.height == height) bitmap else Bitmap.createScaledBitmap(bitmap, width, height, true)
        val pixels = IntArray(width * height)
        frame.getPixels(pixels, 0, width, 0, 0, width, height)
        val indexed = ByteArray(pixels.size) { i ->
            val p = pixels[i]
            val r = minOf((((p shr 16) and 0xFF) + 25) / 51, 5)
            val g = minOf((((p shr 8) and 0xFF) + 25) / 51, 5)
            val b = minOf(((p and 0xFF) + 25) / 51, 5)
            (r * 36 + g * 6 + b).toByte()
        }
        // Graphic control extension
        out.write(0x21); out.write(0xF9); out.write(4); out.write(0x00)
        writeShort((delayMs / 10).coerceAtLeast(2)); out.write(0); out.write(0)
        // Image descriptor
        out.write(0x2C); writeShort(0); writeShort(0); writeShort(width); writeShort(height); out.write(0)
        out.write(8)
        val data = lzw(indexed, 8)
        var pos = 0
        while (pos < data.size) {
            val n = minOf(255, data.size - pos)
            out.write(n); out.write(data, pos, n); pos += n
        }
        out.write(0)
        if (frame !== bitmap) frame.recycle()
    }

    fun finish() {
        if (!started) writeHeader()
        out.write(0x3B)
        out.flush()
    }

    private fun lzw(indexed: ByteArray, minCode: Int): ByteArray {
        val clear = 1 shl minCode
        val eoi = clear + 1
        val bytes = ByteArrayOutputStream()
        var cur = 0
        var curBits = 0
        fun emit(code: Int, size: Int) {
            cur = cur or (code shl curBits)
            curBits += size
            while (curBits >= 8) {
                bytes.write(cur and 0xFF); cur = cur ushr 8; curBits -= 8
            }
        }
        var dict = HashMap<Int, Int>()
        var next = eoi + 1
        var size = minCode + 1
        emit(clear, size)
        var prefix = indexed[0].toInt() and 0xFF
        for (i in 1 until indexed.size) {
            val k = indexed[i].toInt() and 0xFF
            val key = (prefix shl 8) or k
            val hit = dict[key]
            if (hit != null) {
                prefix = hit
            } else {
                emit(prefix, size)
                if (next < 4096) {
                    dict[key] = next++
                    if (next > (1 shl size) && size < 12) size++
                } else {
                    emit(clear, size)
                    dict = HashMap(); next = eoi + 1; size = minCode + 1
                }
                prefix = k
            }
        }
        emit(prefix, size)
        emit(eoi, size)
        if (curBits > 0) bytes.write(cur and 0xFF)
        return bytes.toByteArray()
    }
}
