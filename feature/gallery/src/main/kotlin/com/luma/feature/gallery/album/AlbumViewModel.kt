package com.luma.feature.gallery.album

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.luma.core.common.LumaResult
import com.luma.core.data.di.LumaGraph
import com.luma.core.model.album.AlbumRef
import com.luma.core.model.album.AlbumSummary
import com.luma.core.model.camera.CameraProfile
import com.luma.core.model.photoset.PhotoSetSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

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

    /** User albums, for the move sheet. */
    val userAlbums: StateFlow<List<AlbumSummary>> =
        summaries.map { list -> list.orEmpty().filter { it.ref is AlbumRef.User } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selecting = MutableStateFlow(false)
    val selecting: StateFlow<Boolean> = _selecting.asStateFlow()
    private val picked = MutableStateFlow<Set<Long>>(emptySet())

    /** Picked sets that are still in this album (a set moved away by another action drops out). */
    val selectedIds: StateFlow<Set<Long>> =
        combine(sets, picked) { list, p -> p intersect list.orEmpty().map { it.set.id }.toSet() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    fun startSelecting(id: Long) {
        _selecting.value = true
        picked.value = setOf(id)
    }

    fun toggle(id: Long) = picked.update { if (id in it) it - id else it + id }

    fun selectAll() {
        picked.value = sets.value.orEmpty().map { it.set.id }.toSet()
    }

    fun clearSelection() {
        _selecting.value = false
        picked.value = emptySet()
    }

    /** Files the selection into [albumId]; null takes it out of its album. */
    fun moveTo(albumId: Long?, onResult: (LumaResult<Unit>) -> Unit) {
        val ids = selectedIds.value
        viewModelScope.launch {
            val r = graph.albums.moveSets(ids, albumId)
            if (r is LumaResult.Ok) clearSelection()
            onResult(r)
        }
    }

    /** Creates an album called [name] and files the selection into it. */
    fun moveToNew(name: String, onResult: (LumaResult<Unit>) -> Unit) {
        val ids = selectedIds.value
        viewModelScope.launch {
            when (val created = graph.albums.create(name)) {
                is LumaResult.Err -> onResult(created)
                is LumaResult.Ok -> {
                    val r = graph.albums.moveSets(ids, created.value)
                    if (r is LumaResult.Ok) clearSelection()
                    onResult(r)
                }
            }
        }
    }

    /** Deletes the selected sets; [onResult] gets how many could not be deleted. */
    fun deleteSelected(onResult: (failed: Int) -> Unit) {
        val ids = selectedIds.value
        viewModelScope.launch {
            val failed = graph.photoSets.deleteSets(ids)
            clearSelection()
            onResult(failed)
        }
    }

    /** One image per selected set; null when none of them has anything to share (or sharing failed). */
    fun share(onResult: (Intent?) -> Unit) {
        val ids = selectedIds.value
        viewModelScope.launch {
            val intent = try {
                val assets = graph.photoSets.coversForShare(ids)
                if (assets.isEmpty()) null else graph.works.shareIntent(assets)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            onResult(intent)
        }
    }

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
