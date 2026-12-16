package com.luma.core.model.media

/**
 * 新建媒体资源时的输入参数模型（尚未分配数据库主键和创建时间）。
 */
data class NewMediaAsset(
    /** 媒体类型。 */
    val kind: MediaKind,
    /** 媒体来源。 */
    val origin: OriginKind,
    /** 应用私有存储内的相对路径。 */
    val storagePath: String,
    /** 可选缩略图相对路径。 */
    val thumbnailPath: String? = null,
    /** 媒体 MIME 类型。 */
    val mimeType: String,
    /** 宽度（像素）。 */
    val widthPx: Int? = null,
    /** 高度（像素）。 */
    val heightPx: Int? = null,
    /** 时长（毫秒）。 */
    val durationMs: Long? = null,
    /** 文件大小（字节）。 */
    val fileSizeBytes: Long? = null,
    /** 原始拍摄时间（UTC 纪元毫秒）。 */
    val capturedAt: Long? = null,
    /** 所属 PhotoSet ID。 */
    val photoSetId: Long? = null,
)
