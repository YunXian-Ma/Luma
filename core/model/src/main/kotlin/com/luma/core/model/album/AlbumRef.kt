package com.luma.core.model.album

/** Which photo sets the gallery shows: everything, the recently active ones, or one user album. */
sealed interface AlbumRef {
    data object All : AlbumRef
    data object Recent : AlbumRef
    data class User(val id: Long) : AlbumRef

    /** Navigation argument: "all", "recent" or the album id. */
    fun routeArg(): String = when (this) {
        All -> "all"
        Recent -> "recent"
        is User -> id.toString()
    }

    companion object {
        /** Unknown or malformed input falls back to [All]. */
        fun parse(arg: String?): AlbumRef = when (arg) {
            null, "all" -> All
            "recent" -> Recent
            else -> arg.toLongOrNull()?.takeIf { it > 0 }?.let(::User) ?: All
        }
    }
}
