package com.luma.core.data.di

import com.luma.core.data.creation.CameraCreation
import com.luma.core.data.repository.AlbumRepository
import com.luma.core.data.repository.AssetManager
import com.luma.core.data.repository.CameraRepository
import com.luma.core.data.repository.MediaRepository
import com.luma.core.data.repository.PhotoSetRepository
import com.luma.core.data.repository.WorkRepository
import com.luma.core.storage.LumaFileStore
import kotlinx.coroutines.flow.StateFlow

/** Dependency graph handed from :app to feature screens (manual DI; features never see :app). */
interface LumaGraph {
    val media: MediaRepository
    val cameras: CameraRepository
    val works: WorkRepository
    val photoSets: PhotoSetRepository
    val albums: AlbumRepository
    val store: LumaFileStore
    val creation: CameraCreation
    val assets: AssetManager
    val remoteAiAvailable: Boolean
    val remoteAiConsent: StateFlow<Boolean>

    suspend fun updateRemoteAiConsent(enabled: Boolean): Boolean
}
