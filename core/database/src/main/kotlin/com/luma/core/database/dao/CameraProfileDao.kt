package com.luma.core.database.dao

import com.luma.core.common.LumaError
import com.luma.core.common.ensure
import com.luma.core.database.LumaDatabase
import com.luma.core.database.mapper.CAMERA_CATEGORY_COLS
import com.luma.core.database.mapper.CAMERA_PROFILE_COLS
import com.luma.core.database.mapper.toCameraCategory
import com.luma.core.database.mapper.toCameraProfile
import com.luma.core.database.sql.query
import com.luma.core.database.sql.queryOne
import com.luma.core.database.sql.run
import com.luma.core.database.sql.scalarLong
import com.luma.core.model.camera.CameraCategory
import com.luma.core.model.camera.CameraProfile
import kotlinx.coroutines.flow.Flow

/** 相机分类与相机配置表（`camera_category` / `camera_profile`）的数据访问对象（DAO）。 */
class CameraProfileDao(private val db: LumaDatabase) {
    /** 按展示顺序观察系统预设的只读相机分类列表。 */
    fun observeCategories(): Flow<List<CameraCategory>> = db.observe(cameraData = true) { c ->
        c.query("SELECT $CAMERA_CATEGORY_COLS FROM camera_category ORDER BY sort_order, camera_category_id") {
            it.toCameraCategory()
        }
    }
    /** 按拨盘顺序观察已解锁且已启用的相机列表（对应索引 `idx_camera_profile_display`）。 */
    fun observeEnabled(): Flow<List<CameraProfile>> = db.observe(cameraData = true) { c ->
        c.query(
            "SELECT $CAMERA_PROFILE_COLS FROM camera_profile WHERE is_enabled = 1 AND is_unlocked = 1 ORDER BY sort_order, camera_profile_id",
        ) { it.toCameraProfile() }
    }

    /** 按拨盘顺序观察全部相机（包含未启用或未解锁的相机）。 */
    fun observeAll(): Flow<List<CameraProfile>> = db.observe(cameraData = true) { c ->
        c.query("SELECT $CAMERA_PROFILE_COLS FROM camera_profile ORDER BY sort_order, camera_profile_id") { it.toCameraProfile() }
    }

    /** 按主键查询相机配置，不存在则返回 null。 */
    suspend fun get(id: Long): CameraProfile? = db.read { c ->
        c.queryOne("SELECT $CAMERA_PROFILE_COLS FROM camera_profile WHERE camera_profile_id = ?", listOf(id)) { it.toCameraProfile() }
    }

    /** 查询已解锁且由资源包驱动的相机 `profile_key` 列表，用于刷新其本地安装的资源包文件。 */
    suspend fun unlockedPackKeys(): List<String> = db.read { c ->
        // 匹配关联了 resource_pack 素材或工作流中声明了 promptPackKey 的已解锁相机
        c.query(
            """SELECT p.profile_key FROM camera_profile p
               WHERE p.is_unlocked = 1 AND (
                 EXISTS (
                   SELECT 1 FROM camera_asset a
                   WHERE a.camera_profile_id = p.camera_profile_id AND a.adapter_key = 'resource_pack'
                 )
                 OR json_extract(p.config_json, '$.workflow.promptPackKey') IS NOT NULL
               )""",
        ) { it.getText(0) }
    }

    /** 按唯一业务键 [key]（`profile_key`）查询相机配置。 */
    suspend fun getByKey(key: String): CameraProfile? = db.read { c ->
        c.queryOne("SELECT $CAMERA_PROFILE_COLS FROM camera_profile WHERE profile_key = ?", listOf(key)) { it.toCameraProfile() }
    }

    /**
     * 启用或隐藏相机。若尝试启用未解锁相机，抛出 [LumaError.CAMERA_LOCKED]；
     * 若尝试隐藏拨盘上最后一台已启用相机，抛出 [LumaError.CAMERA_LAST_APPLIED]；
     * 若相机不存在则静默忽略。
     */
    suspend fun setEnabled(id: Long, enabled: Boolean) = db.write(cameraData = true) { c ->
        val unlocked = c.queryOne("SELECT is_unlocked FROM camera_profile WHERE camera_profile_id = ?", listOf(id)) { it.getLong(0) == 1L }
            ?: return@write
        if (enabled) ensure(unlocked, LumaError.CAMERA_LOCKED)
        else {
            // 确保拨盘上至少保留一台已解锁且已启用的相机
            val others = c.scalarLong(
                "SELECT COUNT(*) FROM camera_profile WHERE is_enabled = 1 AND is_unlocked = 1 AND camera_profile_id <> ?",
                listOf(id),
            )
            ensure(others > 0, LumaError.CAMERA_LAST_APPLIED)
        }
        c.run("UPDATE camera_profile SET is_enabled = ? WHERE camera_profile_id = ?", listOf(enabled, id))
    }

    /** 解锁指定相机配置。 */
    suspend fun unlock(id: Long) = db.write(cameraData = true) { c ->
        c.run("UPDATE camera_profile SET is_unlocked = 1 WHERE camera_profile_id = ?", listOf(id))
    }

    /** 重写 `sort_order`，使 [orderedIds] 按给定顺序排在最前，其余未列出的相机顺延排在后面。 */
    suspend fun reorder(orderedIds: List<Long>) = db.write(cameraData = true) { c ->
        val rest = c.query("SELECT camera_profile_id FROM camera_profile ORDER BY sort_order, camera_profile_id") { it.getLong(0) }
            .filterNot { it in orderedIds }
        // 以步长 10 分配排序值，便于后续插入微调
        (orderedIds.distinct() + rest).forEachIndexed { index, id ->
            c.run("UPDATE camera_profile SET sort_order = ? WHERE camera_profile_id = ?", listOf((index + 1) * 10, id))
        }
    }
}
