package com.luma.core.data.di

import com.luma.core.creation.provider.ModelEndpointSettings
import com.luma.core.data.repository.AlbumRepository
import com.luma.core.data.repository.AssetManager
import com.luma.core.data.repository.CameraPackUnlocker
import com.luma.core.data.repository.CameraRepository
import com.luma.core.data.repository.MediaRepository
import com.luma.core.data.repository.PhotoSetRepository
import com.luma.core.data.repository.WorkRepository
import com.luma.core.image.workflow.SubjectSegmenter
import com.luma.core.storage.LumaFileStore
import kotlinx.coroutines.flow.StateFlow

/** Dependency graph handed from :app to feature screens (manual DI; features never see :app). */
interface LumaGraph {
    val media: MediaRepository
    val cameras: CameraRepository
    val cameraPackUnlocker: CameraPackUnlocker
    val works: WorkRepository
    val photoSets: PhotoSetRepository
    val albums: AlbumRepository
    val store: LumaFileStore
    val assets: AssetManager
    val subjectSegmenter: SubjectSegmenter
    val remoteAiAvailable: Boolean
    val remoteAiConsent: StateFlow<Boolean>
    val imageModelSettings: StateFlow<ModelEndpointSettings>

    suspend fun updateRemoteAiConsent(enabled: Boolean): Boolean
    suspend fun updateImageModelSettings(settings: ModelEndpointSettings): Boolean
}
