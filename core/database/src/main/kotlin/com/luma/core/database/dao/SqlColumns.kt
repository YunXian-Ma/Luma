package com.luma.core.database.dao

/** "a, b" -> "s.a, s.b" for a comma-separated column constant such as MEDIA_COLS. */
internal fun aliased(cols: String, alias: String): String = cols.split(", ").joinToString(", ") { "$alias.$it" }
