package com.luma.core.model.photoset

import com.luma.core.model.asset
import com.luma.core.model.work
import com.luma.core.model.work.WorkKind
import com.luma.core.model.work.WorkStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoSetItemsTest {
    private val original = asset(1, createdAt = 100)

    @Test
    fun newestFirstWithProcessingOnTopAndOriginalLast() {
        val done = work(10, createdAt = 300, outputs = listOf(asset(11, 300)))
        val older = work(20, createdAt = 200, outputs = listOf(asset(21, 200)))
        val busy = work(30, createdAt = 150, status = WorkStatus.PROCESSING, inputs = listOf(original))
        val keys = PhotoSetItems.order(original, listOf(older, busy, done)).map { it.key }
        assertEquals(listOf("w30", "w10", "w20", "o1"), keys)
    }

    @Test
    fun primaryAssetUsesOutputsExceptForGridWhichUsesItsSquareInput() {
        val square = asset(5, 110)
        val grid = work(40, 120, kind = WorkKind.IMAGE_SPLIT, inputs = listOf(square), outputs = listOf(asset(41, 120), asset(42, 120)))
        val cutout = work(50, 130, inputs = listOf(original), outputs = listOf(asset(51, 130)))
        val pending = work(60, 140, status = WorkStatus.PROCESSING, inputs = listOf(original))
        assertEquals(5L, PhotoSetItems.primaryAsset(PhotoSetItem.Creation(grid))?.id)
        assertEquals(51L, PhotoSetItems.primaryAsset(PhotoSetItem.Creation(cutout))?.id)
        assertEquals(1L, PhotoSetItems.primaryAsset(PhotoSetItem.Creation(pending))?.id)
        assertEquals(1L, PhotoSetItems.primaryAsset(PhotoSetItem.Original(original))?.id)
    }

    @Test
    fun summaryFlagsProcessingAndUnseenAndKeepsThreeDistinctPreviews() {
        val set = PhotoSet(7, rootAssetId = 1, coverAssetId = null, lastActivityAt = 0, createdAt = 0)
        val unseen = work(10, 300, outputs = listOf(asset(11, 300)), viewedAt = null)
        val busy = work(20, 250, status = WorkStatus.PROCESSING, inputs = listOf(original))
        val seen = work(30, 200, outputs = listOf(asset(31, 200)))
        val summary = PhotoSetItems.summarize(set, PhotoSetItems.order(original, listOf(unseen, busy, seen)))
        assertEquals(4, summary.itemCount)
        assertTrue(summary.processing)
        assertTrue(summary.unseen)
        assertEquals(listOf(1L, 11L, 31L), summary.previews.map { it.id })
    }

    @Test
    fun emptySetSummarizesToNothing() {
        val set = PhotoSet(7, rootAssetId = null, coverAssetId = null, lastActivityAt = 0, createdAt = 0)
        val summary = PhotoSetItems.summarize(set, emptyList())
        assertEquals(0, summary.itemCount)
        assertTrue(summary.previews.isEmpty())
        assertFalse(summary.processing)
        assertNull(summary.latest)
    }

    @Test
    fun exportsOutputsForCreationsAndTheFileForOriginals() {
        val grid = work(40, 120, kind = WorkKind.IMAGE_SPLIT, inputs = listOf(asset(5, 110)), outputs = listOf(asset(41, 120), asset(42, 120)))
        assertEquals(listOf(41L, 42L), PhotoSetItems.exportAssets(PhotoSetItem.Creation(grid)).map { it.id })
        assertEquals(listOf(1L), PhotoSetItems.exportAssets(PhotoSetItem.Original(original)).map { it.id })
    }

    @Test
    fun pageIndexFindsTheRequestedOriginalOrCreationOutput() {
        val creation = work(10, createdAt = 200, outputs = listOf(asset(11, 200)))
        val items = listOf(PhotoSetItem.Creation(creation), PhotoSetItem.Original(original))

        assertEquals(1, PhotoSetItems.pageIndexForAsset(items, assetId = 1))
        assertEquals(0, PhotoSetItems.pageIndexForAsset(items, assetId = 11))
        assertNull(PhotoSetItems.pageIndexForAsset(items, assetId = 99))
    }

    @Test
    fun pageIndexFindsTheRequestedGeneratedImageAsWellAsAnOriginal() {
        val generated = work(10, createdAt = 200, outputs = listOf(asset(11, 200)))
        val items = listOf(PhotoSetItem.Creation(generated), PhotoSetItem.Original(original))

        assertEquals(0, PhotoSetItems.pageIndexForAsset(items, assetId = 11))
        assertEquals(1, PhotoSetItems.pageIndexForAsset(items, assetId = 1))
        assertNull(PhotoSetItems.pageIndexForAsset(items, assetId = 99))
    }

    @Test
    fun newestPhotoPerSetCanBeSelectedWhenItIsAGeneratedOutput() {
        val original = asset(1, createdAt = 100)
        val olderWork = work(10, createdAt = 200, outputs = listOf(asset(11, 200)))
        val latestWork = work(20, createdAt = 300, outputs = listOf(asset(21, 300)))
        val items = PhotoSetItems.order(original, listOf(olderWork, latestWork))

        assertEquals(0, PhotoSetItems.pageIndexForAsset(items, assetId = 21))
    }
}
