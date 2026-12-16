package com.luma.feature.gallery.set

import com.luma.core.model.photoset.PhotoSetItem
import com.luma.core.model.photoset.PhotoSetItems

/**
 * 从时间线或时光合集跳转进入照片集时，用于跟踪“定位到指定资产（initialAssetId）”的状态机。
 */
internal sealed interface InitialAssetSelection {
    /** 未请求指定资产定位（普通打开照片集）。 */
    data object NotRequested : InitialAssetSelection
    /** 正在等待照片集条目列表加载完成以解析目标页码。 */
    data class Pending(val assetId: Long) : InitialAssetSelection
    /** 已在照片集中找到目标资产及其所在页码 [pageIndex]。 */
    data class Selected(val assetId: Long, val pageIndex: Int) : InitialAssetSelection
    /** 目标资产在当前照片集中不存在或已不可用。 */
    data class Unavailable(val assetId: Long) : InitialAssetSelection
}

/** 根据最新的照片集条目列表 [items] 推进初始资产定位状态。 */
internal fun InitialAssetSelection.resolve(items: List<PhotoSetItem>?): InitialAssetSelection = when (this) {
    InitialAssetSelection.NotRequested -> this
    is InitialAssetSelection.Pending -> {
        if (items == null) {
            this
        } else {
            val page = PhotoSetItems.pageIndexForAsset(items, assetId)
            if (page == null) InitialAssetSelection.Unavailable(assetId) else InitialAssetSelection.Selected(assetId, page)
        }
    }
    is InitialAssetSelection.Selected -> resolveKnownSelection(assetId, items, this)
    is InitialAssetSelection.Unavailable -> resolveKnownSelection(assetId, items, this)
}

/** 当用户主动删除了被定位的资产所属条目时，解除初始资产锁定以允许空集正常退出。 */
internal fun InitialAssetSelection.assetDeleted(assetId: Long): InitialAssetSelection =
    if (this !is InitialAssetSelection.NotRequested && requestedAssetId() == assetId) {
        InitialAssetSelection.NotRequested
    } else {
        this
    }

/**
 * 计算仅在目标资产首次变为可见时应跳转的页码。
 * 后续列表变化（例如顶部插入新的二创作品）不应把用户的当前页强行拉回原图。
 */
internal fun InitialAssetSelection.initialScrollPage(resolved: InitialAssetSelection): Int? =
    if (this !is InitialAssetSelection.Selected && resolved is InitialAssetSelection.Selected) resolved.pageIndex else null

/** 返回当前状态正在追踪的资产 ID；未请求定位时返回 null。 */
internal fun InitialAssetSelection.requestedAssetId(): Long? = when (this) {
    InitialAssetSelection.NotRequested -> null
    is InitialAssetSelection.Pending -> assetId
    is InitialAssetSelection.Selected -> assetId
    is InitialAssetSelection.Unavailable -> assetId
}

/** 在列表已加载的情况下重新校验已知资产 ID 的页码位置。 */
private fun resolveKnownSelection(
    assetId: Long,
    items: List<PhotoSetItem>?,
    current: InitialAssetSelection,
): InitialAssetSelection {
    val page = items?.let { PhotoSetItems.pageIndexForAsset(it, assetId) }
    return when {
        items == null -> current
        page == null -> InitialAssetSelection.Unavailable(assetId)
        else -> InitialAssetSelection.Selected(assetId, page)
    }
}
