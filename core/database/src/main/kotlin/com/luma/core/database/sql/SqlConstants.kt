package com.luma.core.database.sql

internal const val NOW_SQL = "CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER)"
