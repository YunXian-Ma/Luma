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

/**
 * 相册首页（GalleryScreen）的状态管理 ViewModel，负责订阅相册摘要列表并提供媒体导入、相册增删改操作。
 */
class GalleryViewModel(private val graph: LumaGraph) : ViewModel() {
    /** 相册摘要列表（依次为“全部”、“最近”及用户自建相册）；首次加载前为 null，避免页面先闪现空状态。 */
    val albums: StateFlow<List<AlbumSummary>?> =
        graph.albums.observeSummaries().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** 从系统媒体选择器导入指定 URI 的照片或视频，并通过回调返回结果。 */
    fun import(uri: Uri, onResult: (LumaResult<*>) -> Unit) {
        viewModelScope.launch { onResult(graph.media.importFromPicker(uri)) }
    }

    /** 创建新相册，回调返回新相册 ID 或错误信息。 */
    fun createAlbum(name: String, onResult: (LumaResult<Long>) -> Unit) {
        viewModelScope.launch { onResult(graph.albums.create(name)) }
    }

    /** 重命名指定用户相册。 */
    fun renameAlbum(id: Long, name: String, onResult: (LumaResult<Unit>) -> Unit) {
        viewModelScope.launch { onResult(graph.albums.rename(id, name)) }
    }

    /** 删除指定用户相册（仅移除相册容器，不会删除其中的照片集）。 */
    fun deleteAlbum(id: Long, onResult: (LumaResult<Unit>) -> Unit) {
        viewModelScope.launch { onResult(graph.albums.delete(id)) }
    }

    /** 用于向 ViewModel 注入 [LumaGraph] 依赖的工厂类。 */
    class Factory(private val graph: LumaGraph) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = GalleryViewModel(graph) as T
    }
}
