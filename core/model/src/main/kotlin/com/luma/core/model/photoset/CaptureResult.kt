package com.luma.core.model.photoset

/**
 * 单次相机拍摄的结果：每次拍摄必定创建一个 PhotoSet；若同时触发了异步创作任务，则 [workId] 非空。
 */
data class CaptureResult(
    /** 本次拍摄创建或关联的 PhotoSet 主键 ID。 */
    val setId: Long,
    /** 若同时发起了创作任务，则为其对应的 CreativeWork ID；仅拍摄原片时为 null。 */
    val workId: Long?,
)
