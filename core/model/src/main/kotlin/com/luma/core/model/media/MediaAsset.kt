package com.luma.core.model.media

/**
 * 已持久化的媒体资源领域模型，对应数据库 `media_asset` 表。
 */
data class MediaAsset(
    /** 媒体资源主键 ID。 */
    val id: Long,
    /** 媒体类型（图片、视频或 GIF）。 */
    val kind: MediaKind,
    /** 媒体来源（相机拍摄、系统选择器导入或创作生成）。 */
    val origin: OriginKind,
    /** 应用私有存储内的相对路径；遵循非破坏性约束，绝不直接持久化 `content://` URI。 */
    val storagePath: String,
    /** 可选缩略图在应用私有存储内的相对路径。 */
    val thumbnailPath: String?,
    /** 媒体文件的 MIME 类型（如 `image/jpeg`、`video/mp4`）。 */
    val mimeType: String,
    /** 媒体宽度（像素），未知时为 null。 */
    val widthPx: Int?,
    /** 媒体高度（像素），未知时为 null。 */
    val heightPx: Int?,
    /** 视频或动图时长（毫秒），静态图时为 null。 */
    val durationMs: Long?,
    /** 文件大小（字节），未知时为 null。 */
    val fileSizeBytes: Long?,
    /** 原始拍摄时间（UTC 纪元毫秒），导入或未知时可能为 null。 */
    val capturedAt: Long?,
    /** 数据库记录创建时间（UTC 纪元毫秒）。 */
    val createdAt: Long,
    /** 所属 [com.luma.core.model.photoset.PhotoSet] 的 ID，未关联时为 null。 */
    val photoSetId: Long? = null,
)
