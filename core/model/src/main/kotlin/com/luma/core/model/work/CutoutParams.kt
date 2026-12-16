package com.luma.core.model.work

import kotlinx.serialization.Serializable

/**
 * 人像抠图创作任务存储于 `creative_work.parameters_json` 的参数结构。
 */
@Serializable
data class CutoutParams(
    /** 作为抠图输入源的 [com.luma.core.model.media.MediaAsset] 主键 ID。 */
    val sourceAssetId: Long,
)
