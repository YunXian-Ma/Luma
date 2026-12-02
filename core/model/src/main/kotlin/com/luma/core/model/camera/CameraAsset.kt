package com.luma.core.model.camera

/** One packaged camera resource; mirrors the `camera_asset` table. */
data class CameraAsset(
    val id: Long,
    val cameraProfileId: Long?,
    val draftKey: String?,
    val kind: AssetKind,
    val storagePath: String,
    val width: Int,
    val height: Int,
    val description: String,
    val adapterKey: String,
    val createdAt: Long,
)
