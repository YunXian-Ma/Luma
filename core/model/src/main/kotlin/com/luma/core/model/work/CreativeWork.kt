package com.luma.core.model.work

/**
 * 创作任务领域模型，对应数据库 `creative_work` 表。
 *
 * 记录一次拍摄、AI 重绘、切图、抠图、抽帧或 GIF 合成任务的状态、相机快照与参数。
 */
data class CreativeWork(
    /** 创作任务主键 ID。 */
    val id: Long,
    /** 创作任务类型。 */
    val kind: WorkKind,
    /** 任务当前执行状态（草稿、处理中、已完成或失败）。 */
    val status: WorkStatus,
    /** 发起任务时使用的相机配置 ID，可能为 null（如相机已被删除）。 */
    val cameraProfileId: Long?,
    /** 发起任务时的相机名称快照，避免相机改名或删除后历史记录丢失名称。 */
    val cameraNameSnapshot: String?,
    /** 发起任务时的相机配置 JSON 快照。 */
    val cameraConfigSnapshotJson: String,
    /** 创作任务专用参数 JSON（如 [CutoutParams]、[SplitParams]、[GifParams]、[FrameParams]）。 */
    val parametersJson: String,
    /** 任务失败时持久化的错误码字符串（由 UI 层通过 `storedErrorText()` 本地化展示）。 */
    val errorMessage: String?,
    /** 已重试/执行次数。 */
    val attemptCount: Int,
    /** 任务创建时间戳（UTC 纪元毫秒）。 */
    val createdAt: Long,
    /** 任务完成时间戳（UTC 纪元毫秒），未完成时为 null。 */
    val completedAt: Long?,
    /** 用户首次查看结果的时间戳（UTC 纪元毫秒），为 null 表示“未读/待揭晓”。 */
    val viewedAt: Long?,
    /** 所属 [com.luma.core.model.photoset.PhotoSet] 的 ID，可能为 null。 */
    val photoSetId: Long? = null,
)
