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
    /** Applied cameras appear on the dial; only unlocked cameras can be applied. */
    val isEnabled: Boolean,
    val isUnlocked: Boolean,
)
