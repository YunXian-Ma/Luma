package com.luma.feature.gallery.set

import com.luma.feature.gallery.Export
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
import com.luma.core.ui.ads.RewardGate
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

/** 撤销删除的等待时间窗口（毫秒）。 */
private const val UNDO_MS = 5_000L

/**
 * 照片集详情页（PhotoSetScreen）的 ViewModel。
 * 负责管理照片集内的条目列表、延迟撤销删除（Undo-Delete）、已读标记、二创重拍、失败重试及保存分享。
 */
class PhotoSetViewModel(private val graph: LumaGraph, setId: Long) : ViewModel() {
    internal val exportGate = RewardGate<Export>(viewModelScope)
    /** 处于撤销窗口内、暂未提交到数据库的待删除条目。 */
    private val pendingDelete = MutableStateFlow<PhotoSetItem?>(null)

    /** 已提交删除但数据库变更流尚未反馈回来的条目 key 集合，防止界面短暂回闪。 */
    private val committedDeletes = MutableStateFlow<Set<String>>(emptySet())
    private var deleteJob: Job? = null

    /** 删除操作需要在界面销毁（onCleared）后仍能完成，因此使用独立的 IO 作用域执行。 */
    private val cleanup = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 照片集内的条目列表；首次加载前为 null，处于待删除或删除提交中的条目会被立即过滤隐藏。 */
    val items: StateFlow<List<PhotoSetItem>?> =
        combine(graph.photoSets.observeItems(setId), pendingDelete, committedDeletes) { items, pending, committed ->
            items.filterNot { it.key == pending?.key || it.key in committed }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    /** 当前已启用的相机配置列表，供底部拨盘进行“再创作”。 */
    val cameras: StateFlow<List<CameraProfile>> =
        graph.cameras.observeEnabled().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    /** 是否展示底部“撤销删除”提示条。 */
    val undoVisible: StateFlow<Boolean> =
        pendingDelete.map { it != null }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** 立即在界面隐藏 [item]，并在撤销窗口（[UNDO_MS]）结束后或页面关闭时真正执行删除。 */
    fun delete(item: PhotoSetItem) {
        deleteJob?.cancel()
        // 若此前已有另一条待删除项，先立即提交前一条再开启新计时
        commitPendingDelete()
        pendingDelete.value = item
        deleteJob = viewModelScope.launch {
            delay(UNDO_MS)
            commitPendingDelete()
        }
    }

    /** 取消待删除计时器并恢复显示条目。 */
    fun undoDelete() {
        deleteJob?.cancel()
        pendingDelete.value = null
    }

    /** 将待删除条目正式提交到持久层；若删除失败则从 [committedDeletes] 移除以恢复显示。 */
    private fun commitPendingDelete() {
        val item = pendingDelete.value ?: return
        committedDeletes.update { it + item.key }
        pendingDelete.value = null
        cleanup.launch {
            // 删除失败时恢复条目展示，避免静默吞错或崩溃
            if (runCatching { graph.photoSets.deleteItem(item) }.isFailure) committedDeletes.update { it - item.key }
        }
    }

    override fun onCleared() {
        // 离开页面时立刻落盘尚未提交的删除操作
        commitPendingDelete()
    }

    /** 将指定条目（创作结果）标记为已查看，消除未读角标。 */
    fun markViewed(item: PhotoSetItem) {
        viewModelScope.launch { runCatching { graph.photoSets.markViewed(item) } }
    }

    /** 使用指定 [camera] 对当前条目发起二次创作。 */
    fun recreate(item: PhotoSetItem, camera: CameraProfile, onResult: (LumaResult<Long>) -> Unit) {
        viewModelScope.launch { onResult(graph.works.recreate(item, camera)) }
    }

    /** 重试失败的创作任务。 */
    fun retry(workId: Long) {
        viewModelScope.launch { runCatching { graph.works.retry(workId) } }
    }

    /** 将当前条目关联的可导出媒体保存到系统相册。 */
    fun save(assets: List<MediaAsset>, onResult: (LumaResult<Int>) -> Unit) {
        viewModelScope.launch { onResult(graph.works.saveAllToGallery(assets)) }
    }

    /** 构建当前条目的系统分享 Intent；无可导出资源时返回 null。 */
    internal fun shareRequest(item: PhotoSetItem): Export.Share? = runCatching {
        PhotoSetItems.exportAssets(item).takeIf { it.isNotEmpty() }?.let { Export.Share(it, graph.works.shareIntent(it)) }
    }.getOrNull()

    /** 获取 [asset] 用于静态预览的本地文件：视频优先返回封面帧，图片返回原文件。 */
    fun file(asset: MediaAsset): File = graph.store.resolve(asset.thumbnailPath?.takeIf { asset.kind == MediaKind.VIDEO } ?: asset.storagePath)

    /** 获取视频资产的原始视频文件。 */
    fun videoFile(asset: MediaAsset): File = graph.store.resolve(asset.storagePath)

    /** 用于向 [PhotoSetViewModel] 注入依赖与照片集 ID 的工厂类。 */
    class Factory(private val graph: LumaGraph, private val setId: Long) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = PhotoSetViewModel(graph, setId) as T
    }
}
