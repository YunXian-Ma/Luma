package com.luma.core.model.photoset

import com.luma.core.model.media.MediaAsset
import com.luma.core.model.work.WorkKind
import com.luma.core.model.work.WorkStatus
import com.luma.core.model.work.WorkWithAssets

/**
 * PhotoSet 条目集合的领域规则工具：负责排序、主图选择、摘要聚合与导出资产解析。
 */
object PhotoSetItems {
    // 画廊叠放卡片最多展示的预览图数量。
    private const val PREVIEW_COUNT = 3

    /** 查找包含指定 [assetId]（原片或创作输出）的条目在 [items] 中的页码索引，未找到返回 null。 */
    fun pageIndexForAsset(items: List<PhotoSetItem>, assetId: Long): Int? =
        items.indexOfFirst { item ->
            containsAsset(item, assetId)
        }.takeIf { it >= 0 }

    /** 判断 [assetId] 是否属于当前条目所展示的原片或创作输出图片。 */
    fun containsAsset(item: PhotoSetItem, assetId: Long): Boolean = when (item) {
        is PhotoSetItem.Original -> item.asset.id == assetId
        is PhotoSetItem.Creation -> item.work.outputs.any { it.id == assetId }
    }

    /**
     * 对 PhotoSet 条目排序：进行中（PROCESSING/DRAFT）的条目置顶，其余按创建时间倒序；
     * 若时间相同，创作条目排在原片之前。
     */
    fun order(original: MediaAsset?, works: List<WorkWithAssets>): List<PhotoSetItem> {
        val items = works.map { PhotoSetItem.Creation(it) } + listOfNotNull(original?.let { PhotoSetItem.Original(it) })
        return items.sortedWith(
            compareByDescending<PhotoSetItem> { it.isBusy() }
                .thenByDescending { it.createdAt }
                .thenBy { if (it is PhotoSetItem.Original) 1 else 0 }
                .thenByDescending { it.key },
        )
    }

    /**
     * 获取条目用于封面预览和二次创作源图的主资产；
     * 切图作品（[WorkKind.IMAGE_SPLIT]）优先取输入原图，其他创作优先取输出图。
     */
    fun primaryAsset(item: PhotoSetItem): MediaAsset? = when (item) {
        is PhotoSetItem.Original -> item.asset
        is PhotoSetItem.Creation -> {
            val w = item.work
            if (w.work.kind == WorkKind.IMAGE_SPLIT) w.inputs.firstOrNull() ?: w.outputs.firstOrNull()
            else w.outputs.firstOrNull() ?: w.inputs.firstOrNull()
        }
    }

    /** 将 [set] 与已排序的 [items] 聚合为画廊网格所需的 [PhotoSetSummary]。 */
    fun summarize(set: PhotoSet, items: List<PhotoSetItem>): PhotoSetSummary = PhotoSetSummary(
        set = set,
        previews = items.mapNotNull(::primaryAsset).distinctBy { it.id }.take(PREVIEW_COUNT),
        itemCount = items.size,
        processing = items.any { it.isBusy() },
        unseen = items.any { it is PhotoSetItem.Creation && it.work.isUnseen },
        latest = items.firstOrNull(),
    )

    /** 获取导出到系统相册或分享时应写入的媒体文件列表。 */
    fun exportAssets(item: PhotoSetItem): List<MediaAsset> = when (item) {
        is PhotoSetItem.Original -> listOf(item.asset)
        is PhotoSetItem.Creation -> item.work.outputs
    }

    // 判断创作条目是否处于活跃或草稿占位状态，需要在列表顶部优先展示。
    private fun PhotoSetItem.isBusy(): Boolean =
        this is PhotoSetItem.Creation && (work.work.status == WorkStatus.PROCESSING || work.work.status == WorkStatus.DRAFT)
}
