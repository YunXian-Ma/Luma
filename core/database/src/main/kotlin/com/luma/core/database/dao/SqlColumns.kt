package com.luma.core.database.dao

/** 为逗号分隔的列名常量（如 `MEDIA_COLS`）统一加上表别名，例如 `"a, b"` -> `"s.a, s.b"`。 */
internal fun aliased(cols: String, alias: String): String = cols.split(", ").joinToString(", ") { "$alias.$it" }
