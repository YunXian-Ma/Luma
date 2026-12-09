package com.luma.core.database.sql

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.execSQL

/** 按 1-based 位置索引绑定参数（支持 null、Long、Int、Boolean、String）。 */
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

/** 执行查询并将每行结果通过 [map] 映射为列表。 */
fun <T> SQLiteConnection.query(sql: String, args: List<Any?> = emptyList(), map: (SQLiteStatement) -> T): List<T> =
    prepare(sql).use { st ->
        st.bindAll(args)
        buildList { while (st.step()) add(map(st)) }
    }

/** 执行查询并返回首行映射结果；无匹配行时返回 null。 */
fun <T> SQLiteConnection.queryOne(sql: String, args: List<Any?> = emptyList(), map: (SQLiteStatement) -> T): T? =
    query(sql, args, map).firstOrNull()

/** 执行无返回值的写操作（INSERT / UPDATE / DELETE / DDL）。 */
fun SQLiteConnection.run(sql: String, args: List<Any?> = emptyList()) {
    prepare(sql).use { st ->
        st.bindAll(args)
        st.step()
    }
}

/** 执行标量查询并返回第一列的 Long 值；无结果时返回 0L。 */
fun SQLiteConnection.scalarLong(sql: String, args: List<Any?> = emptyList()): Long =
    queryOne(sql, args) { it.getLong(0) } ?: 0L

/** 执行 INSERT 语句并返回新插入行的 `last_insert_rowid()`。 */
fun SQLiteConnection.insert(sql: String, args: List<Any?>): Long {
    run(sql, args)
    return scalarLong("SELECT last_insert_rowid()")
}

/** 读取可空 Long 列。 */
fun SQLiteStatement.longOrNull(col: Int): Long? = if (isNull(col)) null else getLong(col)
/** 读取可空 Int 列。 */
fun SQLiteStatement.intOrNull(col: Int): Int? = if (isNull(col)) null else getLong(col).toInt()
/** 读取可空 String 列。 */
fun SQLiteStatement.textOrNull(col: Int): String? = if (isNull(col)) null else getText(col)

/** 使用 `BEGIN IMMEDIATE` 开启写事务，成功则提交，异常时回滚。 */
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
 * 将 `schema.sql` 拆分为可独立执行的 SQL 语句列表。
 * 会剥离行内注释，并将触发器主体（`CREATE TRIGGER ... END;`）保留为单条完整语句。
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
        // 触发器内部包含分号，必须等到独立的 END; 才算语句结束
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
