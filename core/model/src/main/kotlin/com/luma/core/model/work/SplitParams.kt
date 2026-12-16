package com.luma.core.model.work

import kotlinx.serialization.Serializable

/**
 * 网格切图（如九宫格）创作任务存储于 `creative_work.parameters_json` 的参数结构；
 * 保留了足够的布局信息以支持再次编辑时精确还原切割线位置。
 */
@Serializable
data class SplitParams(
    /** 作为切图输入源的媒体资产 ID。 */
    val sourceAssetId: Long,
    /** 切分行数，默认 3 行。 */
    val rows: Int = 3,
    /** 切分列数，默认 3 列。 */
    val columns: Int = 3,
    /** 各行相对高度权重（使用时归一化）；为空表示等高切分。 */
    val rowWeights: List<Float> = emptyList(),
    /** 各列相对宽度权重（使用时归一化）；为空表示等宽切分。 */
    val columnWeights: List<Float> = emptyList(),
    /** 是否在切图前将源图（或视频首帧）居中裁剪为正方形。 */
    val square: Boolean = false,
)
