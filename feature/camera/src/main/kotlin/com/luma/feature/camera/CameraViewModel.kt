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

/** 将选中的相机索引钳制在当前有效列表范围内。 */
internal fun clampCameraSelectionIndex(index: Int, cameraCount: Int): Int =
    index.coerceIn(0, (cameraCount - 1).coerceAtLeast(0))

/**
 * 相机取景页面的 ViewModel：
 * 订阅已启用的相机列表与相册角标状态，并在相机顺序调整或隐藏时保持当前选中相机不漂移，
 * 同时协调照片、视频与 GIF 片段的落库与后台创作任务。
 */
class CameraViewModel(private val graph: LumaGraph) : ViewModel() {
    val cameras: StateFlow<List<CameraProfile>> =
        graph.cameras.observeEnabled().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val badge: StateFlow<GalleryBadge> =
        graph.works.observeBadge().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), GalleryBadge(0, 0))

    private val _selected = MutableStateFlow(0)
    val selected = _selected.asStateFlow()
    private var selectedId: Long? = null

    init {
        // 相机管理页可能会重排或隐藏镜头；通过记录 selectedId 让转盘尽量停留在同一台相机上
        viewModelScope.launch {
            cameras.collect { list ->
                val index = selectedId?.let { id -> list.indexOfFirst { it.id == id }.takeIf { it >= 0 } }
                _selected.value = index ?: clampCameraSelectionIndex(_selected.value, list.size)
            }
        }
    }

    /** 切换当前选中的相机索引并记录其 ID。 */
    fun select(index: Int) {
        _selected.value = clampCameraSelectionIndex(index, cameras.value.size)
        selectedId = cameras.value.getOrNull(_selected.value)?.id
    }

    /** 在临时存储目录中创建用于拍摄/录制的临时文件。 */
    fun newTempFile(ext: String): File = graph.store.newFile(StoreDir.TEMP, ext, "cap_").second

    /** 处理静态照片拍摄结果并入库。 */
    fun onPhoto(temp: File, camera: CameraProfile, done: (CaptureResult?) -> Unit) {
        viewModelScope.launch { done((graph.works.finishPhoto(temp, camera) as? LumaResult.Ok)?.value) }
    }

    /** 处理常规视频录制结果并入库。 */
    fun onVideo(temp: File, done: (CaptureResult?) -> Unit) {
        viewModelScope.launch { done((graph.works.finishVideo(temp) as? LumaResult.Ok)?.value) }
    }

    /** 处理 GIF 相机录制的片段与采样帧序列，入库后立即回收临时帧位图。 */
    fun onGifClip(temp: File, camera: CameraProfile, frames: List<Bitmap>, delaysMs: List<Int>, done: (CaptureResult?) -> Unit) {
        viewModelScope.launch {
            val result = graph.works.finishGifClip(temp, camera, frames, delaysMs)
            frames.forEach { it.recycle() }
            done((result as? LumaResult.Ok)?.value)
        }
    }

    /** 挂起直到指定创作任务离开处理中状态，并返回其最终状态。 */
    suspend fun awaitFinished(workId: Long): WorkStatus? =
        graph.works.observe(workId).first { it == null || it.work.status != WorkStatus.PROCESSING }?.work?.status

    class Factory(private val graph: LumaGraph) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = CameraViewModel(graph) as T
    }
}
