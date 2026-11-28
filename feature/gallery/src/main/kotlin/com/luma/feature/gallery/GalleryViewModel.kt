package com.luma.feature.gallery

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.luma.core.common.LumaResult
import com.luma.core.data.di.LumaGraph
import com.luma.core.model.camera.CameraProfile
import com.luma.core.model.media.AssetWithWorkCount
import com.luma.core.model.work.WorkWithAssets
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class GalleryViewModel(private val graph: LumaGraph) : ViewModel() {
    val originals: StateFlow<List<AssetWithWorkCount>> =
        graph.media.observeRecentOriginals(60).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val works: StateFlow<List<WorkWithAssets>> =
        graph.works.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val cameras: StateFlow<List<CameraProfile>> =
        graph.cameras.observeEnabled().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun import(uri: Uri, message: (String) -> Unit) {
        viewModelScope.launch {
            when (val r = graph.media.importFromPicker(uri)) {
                is LumaResult.Ok -> message("已导入")
                is LumaResult.Err -> message("导入失败：${r.message}")
            }
        }
    }

    fun retry(workId: Long) = viewModelScope.launch { graph.works.retry(workId) }
    fun deleteWork(workId: Long) = viewModelScope.launch { graph.works.delete(workId) }

    class Factory(private val graph: LumaGraph) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = GalleryViewModel(graph) as T
    }
}
