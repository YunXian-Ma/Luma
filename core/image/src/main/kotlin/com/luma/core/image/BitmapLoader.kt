package com.luma.core.image

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import com.luma.core.common.LumaError
import com.luma.core.common.fail
import java.io.File

/** 位图加载、EXIF 方向校正、缩放裁剪与磁盘编码工具。 */
object BitmapLoader {
    /** 对 [file] 进行降采样解码，使最长边不超过 [maxSide]，并按 EXIF 方向信息自动旋转校正。 */
    fun load(file: File, maxSide: Int = 2048): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        // 按 2 的幂次递增 inSampleSize，在保证画质的前提下降低解码内存峰值
        var sample = 1
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        while (longest / (sample * 2) >= maxSide) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = BitmapFactory.decodeFile(file.absolutePath, opts) ?: fail(LumaError.DECODE_FAILED)
        val orientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)
        }.getOrDefault(1)
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bmp
        val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(degrees) }, true)
        if (rotated !== bmp) bmp.recycle()
        return rotated
    }

    /** 将位图压缩保存为 JPEG 文件（自动创建父目录）。 */
    fun saveJpeg(bmp: Bitmap, file: File, quality: Int = 92) {
        file.parentFile?.mkdirs()
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, quality, it) }
    }

    /** 将位图无损保存为 PNG 文件（保留 Alpha 透明通道）。 */
    fun savePng(bmp: Bitmap, file: File) {
        file.parentFile?.mkdirs()
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** 仅解析图片文件头的像素宽高（宽 to 高），不分配像素内存。 */
    fun bounds(file: File): Pair<Int, Int> {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, o)
        return o.outWidth to o.outHeight
    }

    /** 裁取 [src] 的居中最大正方形；若原图已是正方形则直接返回 [src] 本身。 */
    fun cropSquare(src: Bitmap): Bitmap {
        val r = SquareCrop.center(src.width, src.height)
        if (r.left == 0 && r.top == 0 && r.size == src.width && r.size == src.height) return src
        return Bitmap.createBitmap(src, r.left, r.top, r.size, r.size)
    }

    /** 加载并生成最长边不超过 [side] 的缩略图。 */
    fun thumbnail(file: File, side: Int = 384): Bitmap {
        val full = load(file, side * 2)
        val scale = side.toFloat() / maxOf(full.width, full.height)
        if (scale >= 1f) return full
        val t = Bitmap.createScaledBitmap(full, (full.width * scale).toInt().coerceAtLeast(1), (full.height * scale).toInt().coerceAtLeast(1), true)
        if (t !== full) full.recycle()
        return t
    }
}
