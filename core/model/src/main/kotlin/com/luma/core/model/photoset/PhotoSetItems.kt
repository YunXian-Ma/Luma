package com.luma.core.model.photoset

import com.luma.core.model.media.MediaAsset
import com.luma.core.model.work.WorkKind
import com.luma.core.model.work.WorkStatus
import com.luma.core.model.work.WorkWithAssets

object PhotoSetItems {
    private const val PREVIEW_COUNT = 3

    /** Page containing a photo set's requested item, whether it is an original or a creation output. */
    fun pageIndexForAsset(items: List<PhotoSetItem>, assetId: Long): Int? =
        items.indexOfFirst { item ->
            containsAsset(item, assetId)
        }.takeIf { it >= 0 }

    /** Whether [assetId] is the image displayed by this set item. */
    fun containsAsset(item: PhotoSetItem, assetId: Long): Boolean = when (item) {
        is PhotoSetItem.Original -> item.asset.id == assetId
        is PhotoSetItem.Creation -> item.work.outputs.any { it.id == assetId }
    }

    /** Processing items first, then newest first; on equal times creations precede the original. */
    fun order(original: MediaAsset?, works: List<WorkWithAssets>): List<PhotoSetItem> {
        val items = works.map { PhotoSetItem.Creation(it) } + listOfNotNull(original?.let { PhotoSetItem.Original(it) })
        return items.sortedWith(
            compareByDescending<PhotoSetItem> { it.isBusy() }
                .thenByDescending { it.createdAt }
                .thenBy { if (it is PhotoSetItem.Original) 1 else 0 }
                .thenByDescending { it.key },
        )
    }

    /** Image used for covers and as the source of a re-creation. */
    fun primaryAsset(item: PhotoSetItem): MediaAsset? = when (item) {
        is PhotoSetItem.Original -> item.asset
        is PhotoSetItem.Creation -> {
            val w = item.work
            if (w.work.kind == WorkKind.IMAGE_SPLIT) w.inputs.firstOrNull() ?: w.outputs.firstOrNull()
            else w.outputs.firstOrNull() ?: w.inputs.firstOrNull()
        }
    }

    fun summarize(set: PhotoSet, items: List<PhotoSetItem>): PhotoSetSummary = PhotoSetSummary(
        set = set,
        previews = items.mapNotNull(::primaryAsset).distinctBy { it.id }.take(PREVIEW_COUNT),
        itemCount = items.size,
        processing = items.any { it.isBusy() },
        unseen = items.any { it is PhotoSetItem.Creation && it.work.isUnseen },
        latest = items.firstOrNull(),
    )

    /** Files written to the system gallery or shared for one item. */
    fun exportAssets(item: PhotoSetItem): List<MediaAsset> = when (item) {
        is PhotoSetItem.Original -> listOf(item.asset)
        is PhotoSetItem.Creation -> item.work.outputs
    }

    private fun PhotoSetItem.isBusy(): Boolean =
        this is PhotoSetItem.Creation && (work.work.status == WorkStatus.PROCESSING || work.work.status == WorkStatus.DRAFT)
}
