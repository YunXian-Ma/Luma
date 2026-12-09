package com.luma.core.model.work

import kotlinx.serialization.Serializable

/**
 * GIF 动图合成或视频裁剪创作任务存储于 `creative_work.parameters_json` 的参数结构。
 */
@Serializable
data class GifParams(
    /** 输入媒体资产 ID 列表（可为单段视频或多张连拍图片）。 */
    val sourceAssetIds: List<Long>,
    /** 截取起始时间（毫秒，视频输入时生效）。 */
    val startMs: Long = 0,
    /** 截取结束时间（毫秒，0 表示到视频末尾）。 */
    val endMs: Long = 0,
    /** 播放倍速（1f 为原速）。 */
    val speed: Float = 1f,
    /** 是否循环播放。 */
    val loop: Boolean = true,
    /** 目标导出帧率（每秒帧数）。 */
    val fps: Int = 10,
    /** 导出图像长边最大像素尺寸。 */
    val maxSide: Int = 480,
    /** 输出格式：`"gif"` 或 `"mp4"`（`"mp4"` 会保留源视频编码）。 */
    val format: String = "gif",
)
