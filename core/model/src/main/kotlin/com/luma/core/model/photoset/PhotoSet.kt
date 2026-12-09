package com.luma.core.model.photoset

/**
 * 一张原片（底稿）及其衍生创作作品的聚合容器，对应数据库 `photo_set` 表。
 *
 * 即使原片本身被删除，只要仍有衍生作品存在，PhotoSet 依然可以独立存续。
 */
data class PhotoSet(
    /** PhotoSet 主键 ID。 */
    val id: Long,
    /** 根原片（底稿）[com.luma.core.model.media.MediaAsset] 的 ID，原片被移除时可能为 null。 */
    val rootAssetId: Long?,
    /** 当前用于卡片展示的封面资产 ID，可能为 null。 */
    val coverAssetId: Long?,
    /** 最近一次活动时间戳（UTC 纪元毫秒），用于画廊排序及“最近”相册窗口判定。 */
    val lastActivityAt: Long,
    /** PhotoSet 创建时间戳（UTC 纪元毫秒）。 */
    val createdAt: Long,
)
