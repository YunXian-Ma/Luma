package com.luma.core.model.camera

data class CapturePreferences(
    val framing: PhotoFraming = PhotoFraming.FULL,
    val grid: Boolean = true,
    val level: Boolean = false,
    val timer: CaptureTimer = CaptureTimer.OFF,
)

data class FrameSize(val width: Float, val height: Float)

enum class PhotoFraming(val id: String, private val ratio: Float?) {
    FULL("full", null),
    THREE_FOUR("3:4", 3f / 4f),
    SQUARE("1:1", 1f),
    NINE_SIXTEEN("9:16", 9f / 16f);

    fun fit(width: Float, height: Float): FrameSize {
        val ratio = ratio ?: return FrameSize(width, height)
        val fittedHeight = minOf(height, width / ratio)
        return FrameSize(minOf(width, fittedHeight * ratio), fittedHeight)
    }

    companion object {
        fun fromId(id: String?): PhotoFraming = entries.firstOrNull { it.id == id } ?: FULL
    }
}

enum class CaptureTimer(val seconds: Int) {
    OFF(0), SHORT(3), LONG(10);

    companion object {
        fun fromSeconds(seconds: Int): CaptureTimer = entries.firstOrNull { it.seconds == seconds } ?: OFF
    }
}
