package com.luma.feature.gallery.set

import com.luma.core.model.media.MediaAsset
import com.luma.core.model.media.MediaKind
import com.luma.core.model.media.OriginKind
import com.luma.core.model.photoset.PhotoSetItem
import org.junit.Assert.assertEquals
import org.junit.Test

class InitialPhotoSelectionTest {
    @Test
    fun keepsSelectionPendingUntilItemsLoadThenSelectsTheRequestedOriginal() {
        val pending = InitialPhotoSelection.Pending(assetId = 22L)

        assertEquals(pending, pending.resolve(items = null))
        assertEquals(
            InitialPhotoSelection.Selected(assetId = 22L, pageIndex = 1),
            pending.resolve(listOf(original(11L), original(22L))),
        )
    }

    @Test
    fun resolvedSelectionTracksTheOriginalAfterItemsAreReordered() {
        val resolved = InitialPhotoSelection.Selected(assetId = 22L, pageIndex = 1)

        assertEquals(
            InitialPhotoSelection.Selected(assetId = 22L, pageIndex = 2),
            resolved.resolve(listOf(original(33L), original(11L), original(22L))),
        )
    }

    @Test
    fun loadedItemsWithoutRequestedOriginalBecomeUnavailable() {
        assertEquals(
            InitialPhotoSelection.Unavailable(assetId = 22L),
            InitialPhotoSelection.Pending(assetId = 22L).resolve(listOf(original(11L))),
        )
    }

    private fun original(id: Long) = PhotoSetItem.Original(
        MediaAsset(
            id = id,
            kind = MediaKind.IMAGE,
            origin = OriginKind.CAMERA,
            storagePath = "originals/$id.jpg",
            thumbnailPath = null,
            mimeType = "image/jpeg",
            widthPx = 100,
            heightPx = 100,
            durationMs = null,
            fileSizeBytes = 10,
            capturedAt = 1,
            createdAt = 1,
            photoSetId = 7,
        ),
    )
}
