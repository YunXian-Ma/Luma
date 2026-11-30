package com.luma.core.model.work

data class CreativeWork(
    val id: Long,
    val kind: WorkKind,
    val status: WorkStatus,
    val cameraProfileId: Long?,
    val cameraNameSnapshot: String?,
    val cameraConfigSnapshotJson: String,
    val parametersJson: String,
    val errorMessage: String?,
    val attemptCount: Int,
    val createdAt: Long,
    val completedAt: Long?,
    val viewedAt: Long?,
    val photoSetId: Long? = null,
)
