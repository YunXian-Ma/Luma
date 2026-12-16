package com.luma.core.model.work

import kotlinx.serialization.Serializable

/**
 * 视频抽帧 / 动作连拍序列创作任务存储于 `creative_work.parameters_json` 的参数结构。
 */
@Serializable
data class FrameParams(
    /** 作为抽帧输入源的视频 [com.luma.core.model.media.MediaAsset] 主键 ID。 */
    val sourceAssetId: Long,
    /** 抽帧模式：`"interval"`（固定间隔）、`"timepoints"`（指定时间点）或 `"sequence"`（动作连拍序列）。 */
    val mode: String = "interval",
    /** 按固定间隔抽帧时的步长（毫秒）。 */
    val intervalMs: Long = 1000,
    /** 指定时间点抽帧时的时间戳列表（毫秒）。 */
    val timesMs: List<Long> = emptyList(),
    /** 序列模式或等分抽帧时的目标帧数。 */
    val count: Int = 8,
    /** 抽帧区间的起始时间（毫秒）。 */
    val startMs: Long = 0,
    /** 抽帧区间的结束时间（毫秒），0 表示到视频末尾。 */
    val endMs: Long = 0,
)
