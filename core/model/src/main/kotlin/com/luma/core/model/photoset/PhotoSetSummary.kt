package com.luma.core.model.photoset

import com.luma.core.model.media.MediaAsset

/** What the gallery grid needs for one stacked card. */
data class PhotoSetSummary(
    val set: PhotoSet,
    /** Up to three primary images, newest first (front of the stack first). */
    val previews: List<MediaAsset>,
    val itemCount: Int,
    val processing: Boolean,
    val unseen: Boolean,
    val latest: PhotoSetItem?,
    /** Id of the user album the set is filed in; null = not filed. Filled in by the DAO. */
    val albumId: Long? = null,
)
