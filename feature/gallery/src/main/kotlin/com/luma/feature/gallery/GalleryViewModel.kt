package com.luma.feature.gallery

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.luma.core.common.LumaResult
import com.luma.core.data.di.LumaGraph
import com.luma.core.model.album.AlbumSummary
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class GalleryViewModel(private val graph: LumaGraph) : ViewModel() {
    /** All, Recent, then user albums; null until the first load so the screen does not flash an empty state. */
    val albums: StateFlow<List<AlbumSummary>?> =
        graph.albums.observeSummaries().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun import(uri: Uri, onResult: (LumaResult<*>) -> Unit) {
        viewModelScope.launch { onResult(graph.media.importFromPicker(uri)) }
    }

    fun createAlbum(name: String, onResult: (LumaResult<Long>) -> Unit) {
        viewModelScope.launch { onResult(graph.albums.create(name)) }
    }

    fun renameAlbum(id: Long, name: String, onResult: (LumaResult<Unit>) -> Unit) {
        viewModelScope.launch { onResult(graph.albums.rename(id, name)) }
    }

    fun deleteAlbum(id: Long, onResult: (LumaResult<Unit>) -> Unit) {
        viewModelScope.launch { onResult(graph.albums.delete(id)) }
    }

    class Factory(private val graph: LumaGraph) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = GalleryViewModel(graph) as T
    }
}
