package com.luma.feature.gallery.set

import com.luma.core.model.media.MediaAsset
import com.luma.core.model.media.MediaKind
import com.luma.core.model.media.OriginKind
import com.luma.core.model.photoset.PhotoSetItem
import com.luma.core.model.work.WorkKind
import com.luma.core.model.work.WorkStatus
import com.luma.core.model.work.WorkWithAssets
import com.luma.core.model.work.CreativeWork
import org.junit.Assert.assertEquals
import org.junit.Test

class InitialAssetSelectionTest {
    @Test
    fun keepsSelectionPendingUntilItemsLoadThenSelectsTheRequestedOriginal() {
        val pending = InitialAssetSelection.Pending(assetId = 22L)

        assertEquals(pending, pending.resolve(items = null))
        assertEquals(
            InitialAssetSelection.Selected(assetId = 22L, pageIndex = 1),
            pending.resolve(listOf(original(11L), original(22L))),
        )
    }

    @Test
    fun selectsANewestGeneratedPhotoInTheSet() {
        val generated = creation(output(42L))

        assertEquals(
            InitialAssetSelection.Selected(assetId = 42L, pageIndex = 0),
            InitialAssetSelection.Pending(assetId = 42L).resolve(listOf(generated, original(11L))),
        )
    }

    @Test
    fun resolvedSelectionTracksTheAssetAfterItemsAreReordered() {
        val resolved = InitialAssetSelection.Selected(assetId = 22L, pageIndex = 1)

        assertEquals(
            InitialAssetSelection.Selected(assetId = 22L, pageIndex = 2),
            resolved.resolve(listOf(original(33L), original(11L), original(22L))),
        )
    }

    @Test
    fun scrollsToTheRequestedAssetOnlyWhenTheSelectionFirstResolves() {
        val pending = InitialAssetSelection.Pending(assetId = 22L)
        val selected = InitialAssetSelection.Selected(assetId = 22L, pageIndex = 1)

        assertEquals(1, pending.initialScrollPage(selected))
        // A re-create inserts a new item at the top: the pager must stay free to jump to it.
        assertEquals(null, selected.initialScrollPage(selected.copy(pageIndex = 2)))
        assertEquals(null, pending.initialScrollPage(InitialAssetSelection.Unavailable(assetId = 22L)))
    }

    @Test
    fun loadedItemsWithoutRequestedAssetBecomeUnavailable() {
        assertEquals(
            InitialAssetSelection.Unavailable(assetId = 22L),
            InitialAssetSelection.Pending(assetId = 22L).resolve(listOf(original(11L))),
        )
    }

    @Test
    fun deletingTheRequestedAssetReleasesTheSelectionAndShowsRemainingItems() {
        val selected = InitialAssetSelection.Selected(assetId = 42L, pageIndex = 0)

        assertEquals(InitialAssetSelection.NotRequested, selected.assetDeleted(assetId = 42L))
    }

    @Test
    fun deletingAnotherAssetDoesNotReleaseTheRequestedSelection() {
        val selected = InitialAssetSelection.Selected(assetId = 42L, pageIndex = 0)

        assertEquals(selected, selected.assetDeleted(assetId = 11L))
    }

    private fun original(id: Long) = PhotoSetItem.Original(media(id, "originals/$id.jpg"))

    private fun output(id: Long) = media(id, "outputs/$id.jpg").copy(origin = OriginKind.GENERATED)

    private fun creation(asset: MediaAsset) = PhotoSetItem.Creation(
        WorkWithAssets(
            work = CreativeWork(
                id = 1L,
                kind = WorkKind.AI_STILL,
                status = WorkStatus.COMPLETED,
                cameraProfileId = null,
                cameraNameSnapshot = null,
                cameraConfigSnapshotJson = "{}",
                parametersJson = "{}",
                errorMessage = null,
                attemptCount = 0,
                createdAt = asset.createdAt,
                completedAt = asset.createdAt,
                viewedAt = null,
                photoSetId = 7L,
            ),
            inputs = emptyList(),
            outputs = listOf(asset),
        ),
    )

    private fun media(id: Long, path: String) = MediaAsset(
        id = id,
        kind = MediaKind.IMAGE,
        origin = OriginKind.CAMERA,
        storagePath = path,
        thumbnailPath = null,
        mimeType = "image/jpeg",
        widthPx = 100,
        heightPx = 100,
        durationMs = null,
        fileSizeBytes = 10,
        capturedAt = 1,
        createdAt = id,
        photoSetId = 7,
    )
}
