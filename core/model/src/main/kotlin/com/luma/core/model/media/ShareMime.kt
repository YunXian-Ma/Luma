package com.luma.core.model.media

/** MIME type for a share intent carrying files of the given types. */
object ShareMime {
    fun of(mimeTypes: List<String>): String {
        val distinct = mimeTypes.distinct()
        return when {
            distinct.isEmpty() -> "image/*"
            distinct.size == 1 -> distinct[0]
            distinct.map { it.substringBefore('/') }.distinct().size == 1 -> distinct[0].substringBefore('/') + "/*"
            else -> "*/*"
        }
    }
}
