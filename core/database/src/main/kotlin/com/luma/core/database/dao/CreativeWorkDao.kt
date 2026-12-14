package com.luma.core.database.dao

import androidx.sqlite.SQLiteConnection
import com.luma.core.database.LumaDatabase
import com.luma.core.database.sql.NOW_SQL
import com.luma.core.database.sql.insert
import com.luma.core.database.sql.longOrNull
import com.luma.core.database.sql.query
import com.luma.core.database.sql.queryOne
import com.luma.core.database.sql.run
import com.luma.core.database.sql.scalarLong
import com.luma.core.model.media.MediaAsset
import com.luma.core.model.media.OriginKind
import com.luma.core.model.work.AssetRole
import com.luma.core.model.work.GalleryBadge
import com.luma.core.model.work.StudioStats
import com.luma.core.model.work.NewWork
import com.luma.core.model.work.WorkWithAssets
import kotlinx.coroutines.flow.Flow

/** 创作任务表（`creative_work`）及其素材关联表的数据访问对象（DAO）。 */
class CreativeWorkDao(private val db: LumaDatabase) {
    /**
     * 插入一条新的创作任务并关联其输入素材列表，同时更新所属照片集的活跃时间与统计信息，返回新建任务 ID。
     */
    suspend fun insert(w: NewWork, inputs: List<Long>): Long = db.write { c ->
        val id = c.insert(
            """INSERT INTO creative_work (work_kind, status, camera_profile_id, camera_name_snapshot,
               camera_config_snapshot_json, parameters_json, photo_set_id) VALUES (?,?,?,?,?,?,?)""",
            listOf(w.kind.code, w.status.code, w.cameraProfileId, w.cameraName, w.cameraConfigSnapshotJson, w.parametersJson, w.photoSetId),
        )
        inputs.forEachIndexed { i, a -> link(c, id, a, AssetRole.INPUT, i) }
        c.touchSet(w.photoSetId)
        c.refreshSet(w.photoSetId)
        id
    }

    /** 在 `creative_work_asset` 中建立任务与媒体素材的关联记录。 */
    private fun link(c: SQLiteConnection, workId: Long, assetId: Long, role: AssetRole, pos: Int) {
        c.run(
            "INSERT INTO creative_work_asset (creative_work_id, media_asset_id, asset_role, position) VALUES (?,?,?,?)",
            listOf(workId, assetId, role.code, pos),
        )
    }

    /**
     * 在同一事务内完成任务：替换输出素材、将任务状态标记为已完成、把输出素材归入任务所属照片集，
     * 并将照片集置顶（更新活跃时间）。
     * 若任务已不存在（例如处理期间被用户删除），则返回 false 且不建立任何关联。
     */
    suspend fun complete(workId: Long, outputs: List<Long>): Boolean = db.write { c ->
        if (c.scalarLong("SELECT COUNT(*) FROM creative_work WHERE creative_work_id = ?", listOf(workId)) == 0L) return@write false
        // 清理旧输出关联后写入最新输出列表
        c.run("DELETE FROM creative_work_asset WHERE creative_work_id = ? AND asset_role = ?", listOf(workId, AssetRole.OUTPUT.code))
        outputs.forEachIndexed { i, a -> link(c, workId, a, AssetRole.OUTPUT, i) }
        c.run(
            "UPDATE creative_work SET status = 2, error_message = NULL, completed_at = $NOW_SQL WHERE creative_work_id = ?",
            listOf(workId),
        )
        val setId = c.queryOne("SELECT photo_set_id FROM creative_work WHERE creative_work_id = ?", listOf(workId)) { it.longOrNull(0) }
            ?: return@write true
        // 将输出素材同步绑定到该照片集，并刷新照片集封面与计数
        outputs.forEach { c.run("UPDATE media_asset SET photo_set_id = ? WHERE media_asset_id = ?", listOf(setId, it)) }
        c.touchSet(setId)
        c.refreshSet(setId)
        true
    }

    /** Only the first retry of a failed attempt may start a replacement worker. */
    suspend fun retryFailed(workId: Long): Boolean = db.write { c ->
        c.run(
            "UPDATE creative_work SET status = 1, error_message = NULL, attempt_count = attempt_count + 1 WHERE creative_work_id = ? AND status = 3",
            listOf(workId),
        )
        c.scalarLong("SELECT changes()") == 1L
    }

    /** 将任务状态标记为失败（status = 3）并持久化错误码或错误信息。 */
    suspend fun markFailed(workId: Long, message: String) = db.write { c ->
        c.run("UPDATE creative_work SET status = 3, error_message = ? WHERE creative_work_id = ?", listOf(message, workId))
    }

    /** 首次查看任务结果时记录 `viewed_at` 时间戳，用于消除未读角标。 */
    suspend fun markViewed(workId: Long) = db.write { c ->
        c.run("UPDATE creative_work SET viewed_at = $NOW_SQL WHERE creative_work_id = ? AND viewed_at IS NULL", listOf(workId))
    }

    /** 按主键查询任务及其输入输出素材详情。 */
    suspend fun get(id: Long): WorkWithAssets? = db.read { c -> c.workById(id) }

    /** 观察指定任务的详情及关联素材变化。 */
    fun observe(id: Long): Flow<WorkWithAssets?> = db.observe { c -> c.workById(id) }

    /** 观察相册入口角标计数：当前处理中任务数与已完成但未查看的任务数。 */
    fun observeBadge(): Flow<GalleryBadge> = db.observe { c ->
        GalleryBadge(
            processing = c.scalarLong("SELECT COUNT(*) FROM creative_work WHERE status = 1").toInt(),
            unseen = c.scalarLong("SELECT COUNT(*) FROM creative_work WHERE status = 2 AND viewed_at IS NULL").toInt(),
        )
    }

    /** 观察工作室统计面板数据：原图数量、已完成 AI 作品数、GIF 动图数。 */
    fun observeStudioStats(): Flow<StudioStats> = db.observe { c ->
        StudioStats(
            photos = c.scalarLong("SELECT COUNT(*) FROM media_asset WHERE origin_kind IN (0, 1)").toInt(),
            aiWorks = c.scalarLong("SELECT COUNT(*) FROM creative_work WHERE status = 2 AND work_kind = 1").toInt(),
            gifs = c.scalarLong("SELECT COUNT(*) FROM media_asset WHERE media_kind = 3").toInt(),
        )
    }

    /** 查询仍处于“处理中”状态的任务 ID 列表（通常用于进程被杀恢复后由 WorkManager 重新入队或标记失败）。 */
    suspend fun processingIds(): List<Long> = db.read { c ->
        c.query("SELECT creative_work_id FROM creative_work WHERE status = 1") { it.getLong(0) }
    }

    /**
     * 删除指定任务、其输出素材以及不再被其他任务使用的生成型输入素材（例如旧版网格的方形裁剪图）。
     * 照片集的原始根图（root）绝不会被删除。返回被删除的媒体资产列表，供调用方清理磁盘文件。
     */
    suspend fun delete(workId: Long): List<MediaAsset> = db.write { c ->
        val w = c.workById(workId) ?: return@write emptyList()
        c.run("DELETE FROM creative_work_asset WHERE creative_work_id = ?", listOf(workId))
        c.run("DELETE FROM creative_work WHERE creative_work_id = ?", listOf(workId))
        val setId = w.work.photoSetId
        val root = setId?.let { c.rootOf(it) }
        // 筛选出既非照片集原图、又不再被任何任务引用的孤立媒体资产
        val orphans = (w.outputs + w.inputs.filter { it.origin == OriginKind.GENERATED })
            .distinctBy { it.id }
            .filter { it.id != root && c.scalarLong("SELECT COUNT(*) FROM creative_work_asset WHERE media_asset_id = ?", listOf(it.id)) == 0L }
        orphans.forEach { c.run("DELETE FROM media_asset WHERE media_asset_id = ?", listOf(it.id)) }
        setId?.let { c.refreshSet(it) }
        orphans
    }
}