package com.luma.core.model.photoset

import com.luma.core.model.media.MediaAsset
import com.luma.core.model.work.WorkWithAssets

/**
 * PhotoSet 详情页中的一个分页条目：可能是原片（[Original]），也可能是某次创作任务（[Creation]）。
 */
sealed interface PhotoSetItem {
    /** 所属 PhotoSet 的 ID。 */
    val photoSetId: Long
    /** 条目创建时间戳（UTC 纪元毫秒）。 */
    val createdAt: Long

    /** 用于列表与 Pager 的稳定唯一键（原片前缀 `o`，创作前缀 `w`）。 */
    val key: String

    /** PhotoSet 中的原始拍摄或导入底稿。 */
    data class Original(val asset: MediaAsset) : PhotoSetItem {
        override val photoSetId: Long get() = asset.photoSetId ?: 0L
        override val createdAt: Long get() = asset.createdAt
        override val key: String get() = "o${asset.id}"
    }

    /** 基于该 PhotoSet 发起的一次创作任务及其输入/输出资产。 */
    data class Creation(val work: WorkWithAssets) : PhotoSetItem {
        override val photoSetId: Long get() = work.work.photoSetId ?: 0L
        override val createdAt: Long get() = work.work.createdAt
        override val key: String get() = "w${work.work.id}"
    }
}
