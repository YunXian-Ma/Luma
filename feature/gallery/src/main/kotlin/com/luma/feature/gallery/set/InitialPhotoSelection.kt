package com.luma.feature.gallery.set

import com.luma.core.model.photoset.PhotoSetItem
import com.luma.core.model.photoset.PhotoSetItems

internal sealed interface InitialPhotoSelection {
    data object NotRequested : InitialPhotoSelection
    data class Pending(val assetId: Long) : InitialPhotoSelection
    data class Selected(val assetId: Long, val pageIndex: Int) : InitialPhotoSelection
    data class Unavailable(val assetId: Long) : InitialPhotoSelection
}

internal fun InitialPhotoSelection.resolve(items: List<PhotoSetItem>?): InitialPhotoSelection = when (this) {
    InitialPhotoSelection.NotRequested -> this
    is InitialPhotoSelection.Pending -> {
        if (items == null) {
            this
        } else {
            val page = PhotoSetItems.originalPageIndex(items, assetId)
            if (page == null) InitialPhotoSelection.Unavailable(assetId) else InitialPhotoSelection.Selected(assetId, page)
        }
    }
    is InitialPhotoSelection.Selected -> resolveKnownSelection(assetId, items, this)
    is InitialPhotoSelection.Unavailable -> resolveKnownSelection(assetId, items, this)
}

private fun resolveKnownSelection(
    assetId: Long,
    items: List<PhotoSetItem>?,
    current: InitialPhotoSelection,
): InitialPhotoSelection {
    val page = items?.let { PhotoSetItems.originalPageIndex(it, assetId) }
    return when {
        items == null -> current
        page == null -> InitialPhotoSelection.Unavailable(assetId)
        else -> InitialPhotoSelection.Selected(assetId, page)
    }
}
