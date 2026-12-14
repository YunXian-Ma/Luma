package com.luma.feature.gallery.album

import com.luma.feature.gallery.Export
import com.luma.core.ui.ads.RewardGate
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.luma.core.common.LumaResult
import com.luma.core.data.di.LumaGraph
import com.luma.core.model.album.AlbumRef
import com.luma.core.model.album.AlbumSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

private const val PAGE_SIZE = 32

/**
 * 相册详情页（AlbumScreen）的 ViewModel，管理照片集列表、多选状态以及移动、分享、删除、重命名相册等操作。
 */
class AlbumViewModel(private val graph: LumaGraph, val ref: AlbumRef) : ViewModel() {
    internal val shareGate = RewardGate<Export.Share>(viewModelScope)
    /** 当前相册下的照片集摘要列表；首次加载完成前为 null。 */
    val membership = graph.photoSets.observeMembership(ref)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    private val visiblePages = MutableStateFlow(0..0)

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val cards = combine(membership, visiblePages) { members, pages ->
        val keys = members.orEmpty().map { it.first }
        val start = ((pages.first - 1).coerceAtLeast(0) * PAGE_SIZE).coerceAtMost(keys.size)
        val end = ((pages.last + 2) * PAGE_SIZE).coerceAtMost(keys.size)
        keys.subList(start, end)
    }.distinctUntilChanged().flatMapLatest(graph.photoSets::observeSummaries)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    fun showRange(first: Int, last: Int) {
        visiblePages.value = first.coerceAtLeast(0) / PAGE_SIZE..last.coerceAtLeast(first).coerceAtLeast(0) / PAGE_SIZE
    }

    private val summaries: StateFlow<List<AlbumSummary>?> =
        graph.albums.observeSummaries().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    /** 当前正在浏览的相册摘要信息。 */
    val album: StateFlow<AlbumSummary?> =
        summaries.map { list -> list?.firstOrNull { it.ref == ref } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** 当正在浏览的用户相册被删除或已不存在时变为 true，用于通知界面自动退出。 */
    val albumGone: StateFlow<Boolean> =
        summaries.map { list -> ref is AlbumRef.User && list != null && list.none { it.ref == ref } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    /** 所有用户自建相册列表，供“移动到相册”底部弹窗选择。 */
    val userAlbums: StateFlow<List<AlbumSummary>> =
        summaries.map { list -> list.orEmpty().filter { it.ref is AlbumRef.User } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selecting = MutableStateFlow(false)
    /** 是否处于批量多选模式。 */
    val selecting: StateFlow<Boolean> = _selecting.asStateFlow()
    private val picked = MutableStateFlow<Set<Long>>(emptySet())

    /** 仍属于当前相册的已选照片集 ID 集合（通过与实时列表求交集，自动剔除已被其他操作移出的项）。 */
    val selectedIds: StateFlow<Set<Long>> =
        combine(membership, picked) { members, ids -> ids intersect members.orEmpty().map { it.first }.toSet() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    /** 长按某张卡片后进入多选模式并默认选中该项。 */
    fun startSelecting(id: Long) {
        _selecting.value = true
        picked.value = setOf(id)
    }

    /** 切换指定照片集的选中状态。 */
    fun toggle(id: Long) = picked.update { if (id in it) it - id else it + id }

    /** 全选当前相册中的所有照片集。 */
    fun selectAll() {
        picked.value = membership.value.orEmpty().map { it.first }.toSet()
    }

    /** 退出多选模式并清空已选集合。 */
    fun clearSelection() {
        _selecting.value = false
        picked.value = emptySet()
    }

    /** 将选中的照片集移动到目标 [albumId]；传 null 表示将其从所属相册移出（仍保留在“全部”中）。 */
    fun moveTo(albumId: Long?, onResult: (LumaResult<Unit>) -> Unit) {
        val ids = selectedIds.value
        viewModelScope.launch {
            val r = graph.albums.moveSets(ids, albumId)
            if (r is LumaResult.Ok) clearSelection()
            onResult(r)
        }
    }

    /** 新建名为 [name] 的相册并将当前选中的照片集移入其中。 */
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

    /** 批量删除选中的照片集；[onResult] 回调删除失败的数量。 */
    fun deleteSelected(onResult: (failed: Int) -> Unit) {
        val ids = selectedIds.value
        viewModelScope.launch {
            val failed = graph.photoSets.deleteSets(ids)
            clearSelection()
            onResult(failed)
        }
    }

    /** 预览和系统分享使用同一批封面。 */
    fun share(onUnavailable: () -> Unit) {
        val ids = selectedIds.value
        viewModelScope.launch {
            val request = try {
                val assets = graph.photoSets.coversForShare(ids)
                if (assets.isEmpty()) null else Export.Share(assets, graph.works.shareIntent(assets))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (request == null) onUnavailable() else shareGate.request(request)
        }
    }

    /** 重命名当前用户相册。 */
    fun renameAlbum(name: String, onResult: (LumaResult<Unit>) -> Unit) {
        val id = (ref as? AlbumRef.User)?.id ?: return
        viewModelScope.launch { onResult(graph.albums.rename(id, name)) }
    }

    /** 删除当前用户相册；[onResult] 在删除完成后触发，确保界面在相册真正移除后再关闭。 */
    fun deleteAlbum(onResult: (LumaResult<Unit>) -> Unit) {
        val id = (ref as? AlbumRef.User)?.id ?: return
        viewModelScope.launch { onResult(graph.albums.delete(id)) }
    }

    /** 用于向 [AlbumViewModel] 注入依赖与目标相册引用的工厂类。 */
    class Factory(private val graph: LumaGraph, private val ref: AlbumRef) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = AlbumViewModel(graph, ref) as T
    }
}
