package com.luma.feature.gallery.set

import com.luma.core.model.photoset.PhotoSetItem
import com.luma.core.model.photoset.PhotoSetItems

internal sealed interface InitialAssetSelection {
    data object NotRequested : InitialAssetSelection
    data class Pending(val assetId: Long) : InitialAssetSelection
    data class Selected(val assetId: Long, val pageIndex: Int) : InitialAssetSelection
    data class Unavailable(val assetId: Long) : InitialAssetSelection
}

internal fun InitialAssetSelection.resolve(items: List<PhotoSetItem>?): InitialAssetSelection = when (this) {
    InitialAssetSelection.NotRequested -> this
    is InitialAssetSelection.Pending -> {
        if (items == null) {
            this
        } else {
            val page = PhotoSetItems.pageIndexForAsset(items, assetId)
            if (page == null) InitialAssetSelection.Unavailable(assetId) else InitialAssetSelection.Selected(assetId, page)
        }
    }
    is InitialAssetSelection.Selected -> resolveKnownSelection(assetId, items, this)
    is InitialAssetSelection.Unavailable -> resolveKnownSelection(assetId, items, this)
}

/** When the selected set item is deliberately deleted, release the initial asset pin. */
internal fun InitialAssetSelection.assetDeleted(assetId: Long): InitialAssetSelection =
    if (this !is InitialAssetSelection.NotRequested && requestedAssetId() == assetId) {
        InitialAssetSelection.NotRequested
    } else {
        this
    }

/**
 * The page to open on, only when a requested asset first becomes visible. Later list changes
 * (e.g. a re-create inserted at the top) must not drag the pager back to the original photo.
 */
internal fun InitialAssetSelection.initialScrollPage(resolved: InitialAssetSelection): Int? =
    if (this !is InitialAssetSelection.Selected && resolved is InitialAssetSelection.Selected) resolved.pageIndex else null

internal fun InitialAssetSelection.requestedAssetId(): Long? = when (this) {
    InitialAssetSelection.NotRequested -> null
    is InitialAssetSelection.Pending -> assetId
    is InitialAssetSelection.Selected -> assetId
    is InitialAssetSelection.Unavailable -> assetId
}

private fun resolveKnownSelection(
    assetId: Long,
    items: List<PhotoSetItem>?,
    current: InitialAssetSelection,
): InitialAssetSelection {
    val page = items?.let { PhotoSetItems.pageIndexForAsset(it, assetId) }
    return when {
        items == null -> current
        page == null -> InitialAssetSelection.Unavailable(assetId)
        else -> InitialAssetSelection.Selected(assetId, page)
    }
}
