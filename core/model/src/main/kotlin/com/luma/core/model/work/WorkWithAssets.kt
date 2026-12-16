package com.luma.core.model.work

import com.luma.core.model.media.MediaAsset

/**
 * 创作任务及其按序关联的输入/输出媒体列表，供画廊卡片与作品揭晓页使用。
 */
data class WorkWithAssets(
    /** 创作任务主实体。 */
    val work: CreativeWork,
    /** 任务输入源媒体列表（按关联顺序）。 */
    val inputs: List<MediaAsset>,
    /** 任务生成输出媒体列表（按关联顺序）。 */
    val outputs: List<MediaAsset>,
) {
    /** 任务已完成且用户尚未查看过结果时为 true。 */
    val isUnseen get() = work.status == WorkStatus.COMPLETED && work.viewedAt == null
}
