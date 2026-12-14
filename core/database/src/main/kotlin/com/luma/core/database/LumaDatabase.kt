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
 * 基于打包版 SQLite 驱动的单连接数据库封装，确保 `docs/database/schema.sql` 中的
 * `STRICT` 表与部分索引在所有受支持的 Android API 级别上都能正常工作。
 */
class LumaDatabase private constructor(openConnection: () -> SQLiteConnection) {
    private val connection by lazy(openConnection)

    /** 串行化所有读写操作的互斥锁，避免并发访问单连接引发竞争。 */
    private val lock = Mutex()
    /** 写事务提交版本号，每次写入递增以触发 [observe] 重新查询。 */
    private val changes = MutableStateFlow(0L)

    /** 在 IO 调度器上加锁执行只读操作。 */
    suspend fun <T> read(block: (SQLiteConnection) -> T): T = withContext(Dispatchers.IO) {
        lock.withLock { block(connection) }
    }

    /** 在 IO 调度器上加锁开启事务执行写入，并在提交后递增 [changes] 通知观察者。 */
    suspend fun <T> write(cameraData: Boolean = false, block: (SQLiteConnection) -> T): T = withContext(Dispatchers.IO) {
        lock.withLock {
            connection.transaction { block(connection) }.also {
                val version = if (cameraData) cameraChanges else changes
                version.value++
            }
        }
    }

    private val cameraChanges = MutableStateFlow(0L)

    fun <T> observe(cameraData: Boolean = false, query: (SQLiteConnection) -> T): Flow<T> =
        (if (cameraData) cameraChanges else changes).mapLatest { read(query) }.flowOn(Dispatchers.IO)

    companion object {
        private const val DB_NAME = "luma.db"
        private const val SCHEMA_ASSET = "schema.sql"

        /** 打开或初始化数据库，启用 WAL 模式并在首次建库后执行增量迁移。 */
        fun open(context: Context): LumaDatabase = LumaDatabase { connect(context) }

        private fun connect(context: Context): SQLiteConnection {
            val file: File = context.getDatabasePath(DB_NAME)
            file.parentFile?.mkdirs()
            val isNew = !file.exists()
            val conn = BundledSQLiteDriver().open(file.absolutePath)
            try {
                // 启用 WAL 日志模式以提升读写性能与崩溃安全性
                conn.execSQL("PRAGMA journal_mode = WAL")
                if (isNew || conn.scalarLong("PRAGMA user_version") == 0L) {
                    createSchema(context, conn)
                }
                conn.transaction { Migrations.migrate(conn) }
                return conn
            } catch (error: Throwable) {
                conn.close()
                throw error
            }
        }

        /** 从 assets 读取 `schema.sql` 并在事务中逐条执行建表语句。 */
        private fun createSchema(context: Context, conn: SQLiteConnection) {
            val script = context.assets.open(SCHEMA_ASSET).bufferedReader().use { it.readText() }
            val statements = splitSqlStatements(script).filterNot {
                // 事务控制与日志模式已由本类统一管理，跳过脚本中的对应语句
                val s = it.trim().uppercase()
                s.startsWith("BEGIN") || s == "COMMIT" || s.startsWith("PRAGMA JOURNAL_MODE")
            }
            conn.transaction {
                statements.forEach { conn.execSQL(it) }
            }
        }
    }
}
