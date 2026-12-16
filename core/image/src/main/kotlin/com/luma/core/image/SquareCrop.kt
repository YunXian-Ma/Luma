package com.luma.core.image

/** 正方形裁剪区域描述（左上角坐标与边长）。 */
data class CropRect(val left: Int, val top: Int, val size: Int)

/** 正方形居中裁剪计算工具。 */
object SquareCrop {
    /** 计算 width × height 图像内部居中的最大正方形裁剪区域。 */
    fun center(width: Int, height: Int): CropRect {
        val size = minOf(width, height)
        return CropRect((width - size) / 2, (height - size) / 2, size)
    }
}
