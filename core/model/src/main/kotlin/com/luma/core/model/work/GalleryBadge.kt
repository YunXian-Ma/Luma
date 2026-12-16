package com.luma.core.model.work

/**
 * 画廊入口角标计数，汇总当前正在处理的任务数与尚未查看的已完成作品数。
 */
data class GalleryBadge(
    /** 处于处理中（PROCESSING）的任务数量。 */
    val processing: Int,
    /** 已完成但尚未被用户查看（`viewedAt == null`）的作品数量。 */
    val unseen: Int,
)
