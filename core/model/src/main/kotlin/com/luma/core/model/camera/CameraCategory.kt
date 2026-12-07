package com.luma.core.model.camera

/** System-defined camera category (read-only catalog grouping stored in `camera_category`). */
data class CameraCategory(
    val id: Long,
    val key: String,
    val sortOrder: Int,
    val labels: Map<String, CameraLabel> = emptyMap(),
) {
    fun labelFor(language: String): CameraLabel? = labels[language] ?: labels["en"] ?: labels.values.firstOrNull()
}
