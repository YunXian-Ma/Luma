package com.luma.core.model.camera

data class CameraProfile(
    val id: Long,
    val key: String,
    val isUserCreated: Boolean,
    val kind: CameraKind,
    val name: String,
    val description: String?,
    val baseProfileId: Long?,
    val prompt: String?,
    val configJson: String,
    val sortOrder: Int,
    val isEnabled: Boolean,
)
