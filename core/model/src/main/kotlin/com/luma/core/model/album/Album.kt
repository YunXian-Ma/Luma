package com.luma.core.model.album

/** Official albums have a [key] and localized names; user albums have a [name]. */
data class Album(
    val id: Long,
    val key: String?,
    val name: String?,
    val isOfficial: Boolean,
    val sortOrder: Int,
    val setCount: Int,
)
