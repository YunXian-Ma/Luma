package com.luma.feature.camera

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.luma.core.common.LumaError
import com.luma.core.common.LumaResult
import com.luma.core.data.di.LumaGraph
import com.luma.core.model.camera.CameraCategory
import com.luma.core.model.camera.CameraProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 相机包管理页的 ViewModel：提供全量相机与分类流，并封装装卸、排序及相机包解锁操作。
 */
class CamerasViewModel(private val graph: LumaGraph) : ViewModel() {
    private val _unlockingCameraIds = MutableStateFlow<Set<Long>>(emptySet())
    internal val unlockingCameraIds: StateFlow<Set<Long>> = _unlockingCameraIds
    val cameras: StateFlow<List<CameraProfile>> =
        graph.cameras.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val categories: StateFlow<List<CameraCategory>> =
        graph.cameras.observeCategories().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** 执行仓库变更并在失败时通过 [onFailure] 回调错误原因。 */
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

    /** 设置指定相机是否在快门转盘上启用。 */
    fun setApplied(camera: CameraProfile, applied: Boolean, onFailure: (LumaError) -> Unit) =
        launchChange(onFailure) { graph.cameras.setEnabled(camera.id, applied) }

    /** 将相机启用（如尚未启用）并按给定 ID 列表重排顺序。 */
    fun addToDialAt(camera: CameraProfile, orderedIds: List<Long>, onFailure: (LumaError) -> Unit) =
        launchChange(onFailure) {
            if (!camera.isEnabled) {
                val enableResult = graph.cameras.setEnabled(camera.id, true)
                if (enableResult is LumaResult.Err) return@launchChange enableResult
            }
            graph.cameras.reorder(orderedIds)
        }

    /** 触发指定相机包的解锁/下载流程。 */
    fun unlock(camera: CameraProfile, onFailure: (LumaError) -> Unit, onSuccess: () -> Unit) {
        if (camera.id in _unlockingCameraIds.value) return
        _unlockingCameraIds.update { it + camera.id }
        viewModelScope.launch {
            try {
                when (val result = graph.cameraPackUnlocker.unlock(camera)) {
                    is LumaResult.Err -> onFailure(result.error)
                    is LumaResult.Ok -> onSuccess()
                }
            } finally {
                _unlockingCameraIds.update { it - camera.id }
            }
        }
    }

    /** 持久化相机列表的新排序。 */
    fun reorder(orderedIds: List<Long>, onFailure: (LumaError) -> Unit) =
        launchChange(onFailure) { graph.cameras.reorder(orderedIds) }

    class Factory(private val graph: LumaGraph) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = CamerasViewModel(graph) as T
    }
}
