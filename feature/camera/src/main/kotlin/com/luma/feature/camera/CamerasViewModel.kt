package com.luma.feature.camera

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.luma.core.common.LumaError
import com.luma.core.common.LumaResult
import com.luma.core.data.di.LumaGraph
import com.luma.core.model.camera.CameraCategory
import com.luma.core.model.camera.CameraProfile
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CamerasViewModel(private val graph: LumaGraph) : ViewModel() {
    val cameras: StateFlow<List<CameraProfile>> =
        graph.cameras.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val categories: StateFlow<List<CameraCategory>> =
        graph.cameras.observeCategories().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Runs [action]; [onFailure] gets the reason when it did not go through. */
    private fun launchChange(
        onFailure: (LumaError) -> Unit,
        onSuccess: () -> Unit = {},
        action: suspend () -> LumaResult<Unit>,
    ) {
        viewModelScope.launch {
            when (val result = action()) {
                is LumaResult.Err -> onFailure(result.error)
                is LumaResult.Ok -> onSuccess()
            }
        }
    }

    fun setApplied(camera: CameraProfile, applied: Boolean, onFailure: (LumaError) -> Unit) =
        launchChange(onFailure) { graph.cameras.setEnabled(camera.id, applied) }

    fun addToDialAt(camera: CameraProfile, orderedIds: List<Long>, onFailure: (LumaError) -> Unit) =
        launchChange(onFailure) {
            if (!camera.isEnabled) {
                val enableResult = graph.cameras.setEnabled(camera.id, true)
                if (enableResult is LumaResult.Err) return@launchChange enableResult
            }
            graph.cameras.reorder(orderedIds)
        }

    fun unlock(camera: CameraProfile, onFailure: (LumaError) -> Unit, onSuccess: () -> Unit) =
        launchChange(onFailure, onSuccess) { graph.cameraPackUnlocker.unlock(camera) }

    fun reorder(orderedIds: List<Long>, onFailure: (LumaError) -> Unit) =
        launchChange(onFailure) { graph.cameras.reorder(orderedIds) }

    class Factory(private val graph: LumaGraph) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = CamerasViewModel(graph) as T
    }
}
