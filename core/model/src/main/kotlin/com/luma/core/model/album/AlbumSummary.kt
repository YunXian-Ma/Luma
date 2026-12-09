package com.luma.core.model.album

import com.luma.core.model.media.MediaAsset

/**
 * 相册卡片渲染所需的摘要信息，包含相册标识、照片集数量以及最多三张封面媒体（按最新优先排序）。
 */
data class AlbumSummary(
    /** 相册引用标识。 */
    val ref: AlbumRef,
    /** 用户相册名称（[AlbumRef.User] 时有值）；All 与 Recent 为 null（由 UI 层做本地化文案）。 */
    val name: String?,
    /** 相册内包含的 PhotoSet 数量。 */
    val count: Int,
    /** 最多三张封面媒体资源列表（最新优先）。 */
    val covers: List<MediaAsset>,
)
