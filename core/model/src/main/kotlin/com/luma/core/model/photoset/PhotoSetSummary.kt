package com.luma.core.model.photoset

import com.luma.core.model.media.MediaAsset

/**
 * 画廊网格中单张叠放卡片所需的 PhotoSet 摘要视图模型。
 */
data class PhotoSetSummary(
    /** 对应的 PhotoSet 基础实体。 */
    val set: PhotoSet,
    /** 最多三张主预览图，按最新优先排列（最靠前的位于叠放卡片最顶层）。 */
    val previews: List<MediaAsset>,
    /** 该 PhotoSet 内包含的条目总数（原片 + 创作）。 */
    val itemCount: Int,
    /** 是否存在正在处理中或草稿态的创作任务。 */
    val processing: Boolean,
    /** 是否存在尚未被用户查看的已完成创作结果。 */
    val unseen: Boolean,
    /** 排序后的最新条目，用于角标或状态提示。 */
    val latest: PhotoSetItem?,
    /** 所属用户相册的 ID；为 null 表示未归档至任何用户相册（由 DAO 层查询填充）。 */
    val albumId: Long? = null,
)
