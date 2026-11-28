package com.luma.core.model.media

data class NewMediaAsset(
    val kind: MediaKind,
    val origin: OriginKind,
    val storagePath: String,
    val thumbnailPath: String? = null,
    val mimeType: String,
    val widthPx: Int? = null,
    val heightPx: Int? = null,
    val durationMs: Long? = null,
    val fileSizeBytes: Long? = null,
    val capturedAt: Long? = null,
    val photoSetId: Long? = null,
)
