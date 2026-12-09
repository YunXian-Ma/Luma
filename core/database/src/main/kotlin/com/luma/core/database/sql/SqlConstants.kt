package com.luma.core.database.sql

/** SQLite 中计算当前 UTC 毫秒级 Epoch 时间戳的 SQL 表达式。 */
internal const val NOW_SQL = "CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER)"
