package com.luma.core.model.photoset

/** One original (底稿) and everything created from it; outlives the original itself. */
data class PhotoSet(
    val id: Long,
    val rootAssetId: Long?,
    val coverAssetId: Long?,
    val lastActivityAt: Long,
    val createdAt: Long,
)
