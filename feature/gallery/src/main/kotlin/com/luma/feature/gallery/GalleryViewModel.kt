package com.luma.feature.gallery

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.luma.core.common.LumaResult
import com.luma.core.data.di.LumaGraph
import com.luma.core.model.album.Album
import com.luma.core.model.camera.CameraProfile
import com.luma.core.model.photoset.PhotoSetSummary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class GalleryViewModel(private val graph: LumaGraph) : ViewModel() {
    val albums: StateFlow<List<Album>> =
        graph.albums.observeAlbums().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val cameras: StateFlow<List<CameraProfile>> =
        graph.cameras.observeEnabled().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _albumId = MutableStateFlow<Long?>(null)
    val albumId: StateFlow<Long?> = _albumId.asStateFlow()

    /** Null until the first load so the screen does not flash the empty state. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val sets: StateFlow<List<PhotoSetSummary>?> = _albumId
        .flatMapLatest { graph.photoSets.observeSummaries(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun selectAlbum(id: Long?) { _albumId.value = id }

    fun import(uri: Uri, onResult: (LumaResult<*>) -> Unit) {
        viewModelScope.launch { onResult(graph.media.importFromPicker(uri)) }
    }

    fun createAlbum(name: String, addSetId: Long?, onResult: (LumaResult<Long>) -> Unit) {
        viewModelScope.launch {
            val r = graph.albums.create(name)
            if (r is LumaResult.Ok && addSetId != null) graph.albums.addSet(r.value, addSetId)
            onResult(r)
        }
    }

    fun renameAlbum(id: Long, name: String, onResult: (LumaResult<Unit>) -> Unit) {
        viewModelScope.launch { onResult(graph.albums.rename(id, name)) }
    }

    fun deleteAlbum(id: Long) {
        if (_albumId.value == id) _albumId.value = null
        viewModelScope.launch { graph.albums.delete(id) }
    }

    fun addToAlbum(albumId: Long, setId: Long) { viewModelScope.launch { graph.albums.addSet(albumId, setId) } }
    fun removeFromAlbum(albumId: Long, setId: Long) { viewModelScope.launch { graph.albums.removeSet(albumId, setId) } }
    fun deleteSet(setId: Long) { viewModelScope.launch { graph.photoSets.deleteSet(setId) } }

    class Factory(private val graph: LumaGraph) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = GalleryViewModel(graph) as T
    }
}
