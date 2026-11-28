package com.luma.core.image

data class CropRect(val left: Int, val top: Int, val size: Int)

object SquareCrop {
    /** Largest centred square inside a width x height image. */
    fun center(width: Int, height: Int): CropRect {
        val size = minOf(width, height)
        return CropRect((width - size) / 2, (height - size) / 2, size)
    }
}
