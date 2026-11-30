package com.luma.core.creation.architect

/** Architect-authored text that the UI localizes: either a string-resource key or literal text. */
sealed interface CreationText {
    data class Key(val key: String, val args: List<String> = emptyList()) : CreationText
    data class Literal(val text: String) : CreationText
}
