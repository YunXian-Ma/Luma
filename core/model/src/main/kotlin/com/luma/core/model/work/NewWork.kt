package com.luma.core.model.work

/**
 * 新建创作任务时的输入参数模型（尚未分配数据库主键和时间戳）。
 */
data class NewWork(
    /** 关联的 PhotoSet 主键 ID。 */
    val photoSetId: Long,
    /** 创作任务类型。 */
    val kind: WorkKind,
    /** 初始任务状态（通常为 [WorkStatus.DRAFT] 或 [WorkStatus.PROCESSING]）。 */
    val status: WorkStatus,
    /** 使用的相机配置 ID，可能为 null。 */
    val cameraProfileId: Long?,
    /** 相机名称快照。 */
    val cameraName: String?,
    /** 相机配置 JSON 快照。 */
    val cameraConfigSnapshotJson: String = "{}",
    /** 创作参数 JSON 字符串。 */
    val parametersJson: String = "{}",
)
