package com.luma.core.creation.architect

/** What the user asked for when starting (or continuing, via [answers]) a camera design conversation. */
data class CreationRequest(
    val text: String,
    val locale: String,
    val referenceImagePath: String? = null,
    val answers: List<String> = emptyList(),
)
