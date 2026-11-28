package com.luma.core.database

import android.content.Context
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.luma.core.database.migration.Migrations
import com.luma.core.database.sql.scalarLong
import com.luma.core.database.sql.splitSqlStatements
import com.luma.core.database.sql.transaction
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Single-connection SQLite store using the bundled SQLite driver so that STRICT tables and
 * partial indexes from docs/database/schema.sql work on every supported API level.
 */
class LumaDatabase private constructor(private val connection: SQLiteConnection) {
    private val lock = Mutex()
    private val changes = MutableStateFlow(0L)

    suspend fun <T> read(block: (SQLiteConnection) -> T): T = withContext(Dispatchers.IO) {
        lock.withLock { block(connection) }
    }

    suspend fun <T> write(block: (SQLiteConnection) -> T): T {
        val result = withContext(Dispatchers.IO) {
            lock.withLock { connection.transaction { block(connection) } }
        }
        changes.value++
        return result
    }

    /** Re-runs [query] whenever any write transaction commits. */
    fun <T> observe(query: (SQLiteConnection) -> T): Flow<T> =
        changes.mapLatest { read(query) }.flowOn(Dispatchers.IO)

    companion object {
        private const val DB_NAME = "luma.db"
        private const val SCHEMA_ASSET = "schema.sql"

        fun open(context: Context): LumaDatabase {
            val file: File = context.getDatabasePath(DB_NAME)
            file.parentFile?.mkdirs()
            val isNew = !file.exists()
            val conn = BundledSQLiteDriver().open(file.absolutePath)
            conn.execSQL("PRAGMA journal_mode = WAL")
            if (isNew || conn.scalarLong("PRAGMA user_version") == 0L) {
                createSchema(context, conn)
            }
            conn.transaction { Migrations.migrate(conn) }
            return LumaDatabase(conn)
        }

        private fun createSchema(context: Context, conn: SQLiteConnection) {
            val script = context.assets.open(SCHEMA_ASSET).bufferedReader().use { it.readText() }
            val statements = splitSqlStatements(script).filterNot {
                // Transaction and journal handling is done by this class.
                val s = it.trim().uppercase()
                s.startsWith("BEGIN") || s == "COMMIT" || s.startsWith("PRAGMA JOURNAL_MODE")
            }
            conn.transaction {
                statements.forEach { conn.execSQL(it) }
            }
        }
    }
}
