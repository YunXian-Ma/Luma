package com.luma.feature.gallery.album

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.luma.core.common.LumaResult
import com.luma.core.data.di.LumaGraph
import com.luma.core.model.album.AlbumRef
import com.luma.core.model.album.AlbumSummary
import com.luma.core.model.camera.CameraProfile
import com.luma.core.model.photoset.PhotoSetSummary
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AlbumViewModel(private val graph: LumaGraph, val ref: AlbumRef) : ViewModel() {
    /** Null until the first load. */
    val sets: StateFlow<List<PhotoSetSummary>?> =
        graph.photoSets.observeSummaries(ref).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val cameras: StateFlow<List<CameraProfile>> =
        graph.cameras.observeEnabled().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val summaries: StateFlow<List<AlbumSummary>?> =
        graph.albums.observeSummaries().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val album: StateFlow<AlbumSummary?> =
        summaries.map { list -> list?.firstOrNull { it.ref == ref } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** True once the user album being viewed no longer exists. */
    val albumGone: StateFlow<Boolean> =
        summaries.map { list -> ref is AlbumRef.User && list != null && list.none { it.ref == ref } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    fun renameAlbum(name: String, onResult: (LumaResult<Unit>) -> Unit) {
        val id = (ref as? AlbumRef.User)?.id ?: return
        viewModelScope.launch { onResult(graph.albums.rename(id, name)) }
    }

    /** [onResult] runs after the delete finished, so the screen closes only once the album is really gone. */
    fun deleteAlbum(onResult: (LumaResult<Unit>) -> Unit) {
        val id = (ref as? AlbumRef.User)?.id ?: return
        viewModelScope.launch { onResult(graph.albums.delete(id)) }
    }

    class Factory(private val graph: LumaGraph, private val ref: AlbumRef) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = AlbumViewModel(graph, ref) as T
    }
}
