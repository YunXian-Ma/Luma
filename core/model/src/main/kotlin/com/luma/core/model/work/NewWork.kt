package com.luma.core.model.work

data class NewWork(
    val photoSetId: Long,
    val kind: WorkKind,
    val status: WorkStatus,
    val cameraProfileId: Long?,
    val cameraName: String?,
    val cameraConfigSnapshotJson: String = "{}",
    val parametersJson: String = "{}",
)
