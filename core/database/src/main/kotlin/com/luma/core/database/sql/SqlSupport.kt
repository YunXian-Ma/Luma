package com.luma.core.database.sql

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.execSQL

/** Binds Long/Int/String/null positionally (1-based). */
private fun SQLiteStatement.bindAll(args: List<Any?>) {
    args.forEachIndexed { i, v ->
        when (v) {
            null -> bindNull(i + 1)
            is Long -> bindLong(i + 1, v)
            is Int -> bindLong(i + 1, v.toLong())
            is Boolean -> bindLong(i + 1, if (v) 1 else 0)
            is String -> bindText(i + 1, v)
            else -> error("Unsupported bind type ${v::class}")
        }
    }
}

fun <T> SQLiteConnection.query(sql: String, args: List<Any?> = emptyList(), map: (SQLiteStatement) -> T): List<T> =
    prepare(sql).use { st ->
        st.bindAll(args)
        buildList { while (st.step()) add(map(st)) }
    }

fun <T> SQLiteConnection.queryOne(sql: String, args: List<Any?> = emptyList(), map: (SQLiteStatement) -> T): T? =
    query(sql, args, map).firstOrNull()

fun SQLiteConnection.run(sql: String, args: List<Any?> = emptyList()) {
    prepare(sql).use { st ->
        st.bindAll(args)
        st.step()
    }
}

fun SQLiteConnection.scalarLong(sql: String, args: List<Any?> = emptyList()): Long =
    queryOne(sql, args) { it.getLong(0) } ?: 0L

fun SQLiteConnection.insert(sql: String, args: List<Any?>): Long {
    run(sql, args)
    return scalarLong("SELECT last_insert_rowid()")
}

fun SQLiteStatement.longOrNull(col: Int): Long? = if (isNull(col)) null else getLong(col)
fun SQLiteStatement.intOrNull(col: Int): Int? = if (isNull(col)) null else getLong(col).toInt()
fun SQLiteStatement.textOrNull(col: Int): String? = if (isNull(col)) null else getText(col)

inline fun <T> SQLiteConnection.transaction(block: () -> T): T {
    execSQL("BEGIN IMMEDIATE")
    return try {
        block().also { execSQL("COMMIT") }
    } catch (e: Throwable) {
        runCatching { execSQL("ROLLBACK") }
        throw e
    }
}

/**
 * Splits schema.sql into executable statements. Comments are dropped; trigger bodies
 * (CREATE TRIGGER ... END;) are kept as one statement.
 */
internal fun splitSqlStatements(script: String): List<String> {
    val out = mutableListOf<String>()
    val cur = StringBuilder()
    var inTrigger = false
    for (raw in script.lines()) {
        val line = raw.substringBefore("--").trimEnd()
        if (line.isBlank()) continue
        if (cur.isEmpty() && line.trimStart().startsWith("CREATE TRIGGER", ignoreCase = true)) inTrigger = true
        cur.append(line).append('\n')
        val ends = line.endsWith(";") && (!inTrigger || line.trim().equals("END;", ignoreCase = true))
        if (ends) {
            out += cur.toString().trim().removeSuffix(";")
            cur.clear()
            inTrigger = false
        }
    }
    if (cur.isNotBlank()) out += cur.toString().trim()
    return out
}
