package com.luma.feature.camera

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.luma.core.common.LumaResult
import com.luma.core.data.di.LumaGraph
import com.luma.core.model.camera.CameraProfile
import com.luma.core.model.photoset.CaptureResult
import com.luma.core.model.work.GalleryBadge
import com.luma.core.model.work.WorkStatus
import com.luma.core.storage.StoreDir
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

internal fun clampCameraSelectionIndex(index: Int, cameraCount: Int): Int =
    index.coerceIn(0, (cameraCount - 1).coerceAtLeast(0))

class CameraViewModel(private val graph: LumaGraph) : ViewModel() {
    val cameras: StateFlow<List<CameraProfile>> =
        graph.cameras.observeEnabled().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val badge: StateFlow<GalleryBadge> =
        graph.works.observeBadge().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), GalleryBadge(0, 0))

    private val _selected = MutableStateFlow(0)
    val selected = _selected.asStateFlow()
    private var selectedId: Long? = null

    init {
        // Managing cameras can reorder or hide them; keep the dial on the same camera.
        viewModelScope.launch {
            cameras.collect { list ->
                val index = selectedId?.let { id -> list.indexOfFirst { it.id == id }.takeIf { it >= 0 } }
                _selected.value = index ?: clampCameraSelectionIndex(_selected.value, list.size)
            }
        }
    }

    fun select(index: Int) {
        _selected.value = clampCameraSelectionIndex(index, cameras.value.size)
        selectedId = cameras.value.getOrNull(_selected.value)?.id
    }

    fun newTempFile(ext: String): File = graph.store.newFile(StoreDir.TEMP, ext, "cap_").second

    fun onPhoto(temp: File, camera: CameraProfile, done: (CaptureResult?) -> Unit) {
        viewModelScope.launch { done((graph.works.finishPhoto(temp, camera) as? LumaResult.Ok)?.value) }
    }

    fun onVideo(temp: File, done: (CaptureResult?) -> Unit) {
        viewModelScope.launch { done((graph.works.finishVideo(temp) as? LumaResult.Ok)?.value) }
    }

    fun onGifClip(temp: File, camera: CameraProfile, frames: List<Bitmap>, delaysMs: List<Int>, done: (CaptureResult?) -> Unit) {
        viewModelScope.launch {
            val result = graph.works.finishGifClip(temp, camera, frames, delaysMs)
            frames.forEach { it.recycle() }
            done((result as? LumaResult.Ok)?.value)
        }
    }

    /** Suspends until the work leaves the processing state; returns its final status. */
    suspend fun awaitFinished(workId: Long): WorkStatus? =
        graph.works.observe(workId).first { it == null || it.work.status != WorkStatus.PROCESSING }?.work?.status

    class Factory(private val graph: LumaGraph) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = CameraViewModel(graph) as T
    }
}
