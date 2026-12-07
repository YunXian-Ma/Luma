package com.luma.core.model.camera

data class CameraProfile(
    val id: Long,
    val key: String,
    val isUserCreated: Boolean,
    val kind: CameraKind,
    val name: String,
    val description: String?,
    val prompt: String?,
    val configJson: String,
    val sortOrder: Int,
    /** Applied cameras appear on the dial; only unlocked cameras can be applied. */
    val isEnabled: Boolean,
    val isUnlocked: Boolean,
    /** Cover image URI (an APK asset today, a download URL later); null falls back to the gradient glyph. */
    val previewRef: String? = null,
    /** Display labels by language tag, read from camera_profile.labels_json. */
    val labels: Map<String, CameraLabel> = emptyMap(),
    /** System category id referencing camera_category.camera_category_id. */
    val categoryId: Long? = null,
) {
    /** The label for [language] ("zh", "en", ...), else English, else any; null when the record has none. */
    fun labelFor(language: String): CameraLabel? = labels[language] ?: labels["en"] ?: labels.values.firstOrNull()
}
