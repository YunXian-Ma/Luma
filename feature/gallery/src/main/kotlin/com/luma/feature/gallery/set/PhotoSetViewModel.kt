package com.luma.feature.gallery.set

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.luma.core.common.LumaResult
import com.luma.core.data.di.LumaGraph
import com.luma.core.model.camera.CameraProfile
import com.luma.core.model.media.MediaAsset
import com.luma.core.model.media.MediaKind
import com.luma.core.model.photoset.PhotoSetItem
import com.luma.core.model.photoset.PhotoSetItems
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val UNDO_MS = 5_000L

class PhotoSetViewModel(private val graph: LumaGraph, setId: Long) : ViewModel() {
    private val pendingDelete = MutableStateFlow<PhotoSetItem?>(null)

    /** Keys whose delete is committed but may not have reached the database yet. */
    private val committedDeletes = MutableStateFlow<Set<String>>(emptySet())
    private var deleteJob: Job? = null

    /** Deletes must survive the screen closing, so they run outside viewModelScope. */
    private val cleanup = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Null until loaded; an item awaiting or undergoing deletion is already hidden. */
    val items: StateFlow<List<PhotoSetItem>?> =
        combine(graph.photoSets.observeItems(setId), pendingDelete, committedDeletes) { items, pending, committed ->
            items.filterNot { it.key == pending?.key || it.key in committed }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val cameras: StateFlow<List<CameraProfile>> =
        graph.cameras.observeEnabled().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val undoVisible: StateFlow<Boolean> =
        pendingDelete.map { it != null }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Hides [item] now and deletes it after the undo window (or when the screen goes away). */
    fun delete(item: PhotoSetItem) {
        deleteJob?.cancel()
        commitPendingDelete()
        pendingDelete.value = item
        deleteJob = viewModelScope.launch {
            delay(UNDO_MS)
            commitPendingDelete()
        }
    }

    fun undoDelete() {
        deleteJob?.cancel()
        pendingDelete.value = null
    }

    private fun commitPendingDelete() {
        val item = pendingDelete.value ?: return
        committedDeletes.update { it + item.key }
        pendingDelete.value = null
        cleanup.launch {
            // A failed delete brings the item back instead of crashing the app.
            if (runCatching { graph.photoSets.deleteItem(item) }.isFailure) committedDeletes.update { it - item.key }
        }
    }

    override fun onCleared() {
        commitPendingDelete()
    }

    fun markViewed(item: PhotoSetItem) {
        viewModelScope.launch { runCatching { graph.photoSets.markViewed(item) } }
    }

    fun recreate(item: PhotoSetItem, camera: CameraProfile, onResult: (LumaResult<Long>) -> Unit) {
        viewModelScope.launch { onResult(graph.works.recreate(item, camera)) }
    }

    fun retry(workId: Long) {
        viewModelScope.launch { runCatching { graph.works.retry(workId) } }
    }

    fun save(item: PhotoSetItem, onResult: (LumaResult<Int>) -> Unit) {
        viewModelScope.launch { onResult(graph.works.saveAllToGallery(PhotoSetItems.exportAssets(item))) }
    }

    fun shareIntent(item: PhotoSetItem): Intent? = runCatching {
        PhotoSetItems.exportAssets(item).takeIf { it.isNotEmpty() }?.let { graph.works.shareIntent(it) }
    }.getOrNull()

    /** Still image to show for [asset]: the poster frame for videos, the file itself otherwise. */
    fun file(asset: MediaAsset): File = graph.store.resolve(asset.thumbnailPath?.takeIf { asset.kind == MediaKind.VIDEO } ?: asset.storagePath)

    fun videoFile(asset: MediaAsset): File = graph.store.resolve(asset.storagePath)

    class Factory(private val graph: LumaGraph, private val setId: Long) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = PhotoSetViewModel(graph, setId) as T
    }
}
