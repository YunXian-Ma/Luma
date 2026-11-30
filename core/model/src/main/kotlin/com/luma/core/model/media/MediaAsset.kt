package com.luma.core.model.media

data class MediaAsset(
    val id: Long,
    val kind: MediaKind,
    val origin: OriginKind,
    /** Relative path inside app-private storage; never a content:// URI. */
    val storagePath: String,
    val thumbnailPath: String?,
    val mimeType: String,
    val widthPx: Int?,
    val heightPx: Int?,
    val durationMs: Long?,
    val fileSizeBytes: Long?,
    val capturedAt: Long?,
    val createdAt: Long,
    val photoSetId: Long? = null,
)
