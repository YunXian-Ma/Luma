package com.luma.core.model.photoset

import com.luma.core.model.media.MediaAsset
import com.luma.core.model.work.WorkWithAssets

/** One page of a photo set: the original or one creation. */
sealed interface PhotoSetItem {
    val photoSetId: Long
    val createdAt: Long

    /** Stable key for lists and pagers. */
    val key: String

    data class Original(val asset: MediaAsset) : PhotoSetItem {
        override val photoSetId: Long get() = asset.photoSetId ?: 0L
        override val createdAt: Long get() = asset.createdAt
        override val key: String get() = "o${asset.id}"
    }

    data class Creation(val work: WorkWithAssets) : PhotoSetItem {
        override val photoSetId: Long get() = work.work.photoSetId ?: 0L
        override val createdAt: Long get() = work.work.createdAt
        override val key: String get() = "w${work.work.id}"
    }
}
