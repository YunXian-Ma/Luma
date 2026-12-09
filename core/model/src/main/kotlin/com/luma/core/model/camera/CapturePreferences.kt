package com.luma.core.model.camera

/**
 * 相机取景与拍摄偏好设置（画幅比例、网格线、水平仪与倒计时）。
 */
data class CapturePreferences(
    /** 当前取景画幅比例。 */
    val framing: PhotoFraming = PhotoFraming.FULL,
    /** 是否显示九宫格构图辅助线。 */
    val grid: Boolean = true,
    /** 是否显示水平仪。 */
    val level: Boolean = false,
    /** 定时拍摄倒计时设置。 */
    val timer: CaptureTimer = CaptureTimer.OFF,
)

/** 适配到取景器容器内的矩形尺寸（像素或 DP）。 */
data class FrameSize(val width: Float, val height: Float)

/**
 * 相机取景画幅比例枚举，[id] 用于持久化存储，[ratio] 为目标宽高比（`null` 表示铺满容器）。
 */
enum class PhotoFraming(val id: String, private val ratio: Float?) {
    /** 全屏铺满。 */
    FULL("full", null),
    /** 3:4 经典竖向比例。 */
    THREE_FOUR("3:4", 3f / 4f),
    /** 1:1 正方形比例。 */
    SQUARE("1:1", 1f),
    /** 9:16 竖屏全幅比例。 */
    NINE_SIXTEEN("9:16", 9f / 16f);

    /** 在不超过给定容器 [width] 与 [height] 的前提下，按当前画幅比例计算最大内接尺寸。 */
    fun fit(width: Float, height: Float): FrameSize {
        val ratio = ratio ?: return FrameSize(width, height)
        val fittedHeight = minOf(height, width / ratio)
        return FrameSize(minOf(width, fittedHeight * ratio), fittedHeight)
    }

    companion object {
        /** 根据持久化字符串 [id] 解析画幅比例，未匹配时回退为 [FULL]。 */
        fun fromId(id: String?): PhotoFraming = entries.firstOrNull { it.id == id } ?: FULL
    }
}

/** 定时拍摄倒计时选项，[seconds] 为等待秒数。 */
enum class CaptureTimer(val seconds: Int) {
    /** 关闭倒计时，立即拍摄。 */
    OFF(0),
    /** 3 秒短倒计时。 */
    SHORT(3),
    /** 10 秒长倒计时。 */
    LONG(10);

    companion object {
        /** 根据秒数还原 [CaptureTimer]，未匹配时回退为 [OFF]。 */
        fun fromSeconds(seconds: Int): CaptureTimer = entries.firstOrNull { it.seconds == seconds } ?: OFF
    }
}
