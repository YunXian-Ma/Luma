package com.luma.core.model.media

/** Integer codes mirror docs/database/schema.sql exactly. */
enum class MediaKind(val code: Int) {
    IMAGE(1), VIDEO(2), GIF(3);

    companion object {
        fun from(code: Int) = entries.first { it.code == code }
    }
}
