package com.luma.core.database.dao

import com.luma.core.database.LumaDatabase
import com.luma.core.database.mapper.CAMERA_ASSET_COLS
import com.luma.core.database.mapper.toCameraAsset
import com.luma.core.database.sql.query
import com.luma.core.database.sql.queryOne
import com.luma.core.model.camera.CameraAsset

/** 相机素材表（`camera_asset`）的数据访问对象（DAO）。 */
class CameraAssetDao(private val db: LumaDatabase) {
    /** 按主键查询单个相机素材，不存在则返回 null。 */
    suspend fun get(id: Long): CameraAsset? = db.read { c ->
        c.queryOne("SELECT $CAMERA_ASSET_COLS FROM camera_asset WHERE camera_asset_id = ?", listOf(id)) { it.toCameraAsset() }
    }

    /** 查询绑定到指定相机配置的首个素材，不存在则返回 null。 */
    suspend fun getForCameraProfile(profileId: Long): CameraAsset? = db.read { c ->
        c.queryOne(
            "SELECT $CAMERA_ASSET_COLS FROM camera_asset WHERE camera_profile_id = ? ORDER BY camera_asset_id LIMIT 1",
            listOf(profileId),
        ) { it.toCameraAsset() }
    }

    /** 返回当前 `camera_asset` 表中仍在引用的所有本地存储路径集合。 */
    suspend fun knownPaths(): Set<String> = db.read { c ->
        c.query("SELECT storage_path FROM camera_asset") { it.getText(0) }.toSet()
    }

    /**
     * 清理无主相机素材记录（草稿素材或已删除相机遗留的素材）：
     * 仅删除不属于新鲜草稿（创建时间早于 [cutoffMs]）且未被任何处理中/失败创作任务的
     * `camera_config_snapshot_json` 按 `assetId` 引用的行。
     * 返回被删除行的 `storage_path` 列表，供调用方继续清理磁盘文件。
     */
    suspend fun deleteUnused(cutoffMs: Long): List<String> = db.write(cameraData = true) { c ->
        // 使用 json_tree 检索状态为 1(PROCESSING) 或 3(FAILED) 的任务快照中是否仍引用该 assetId
        c.query(
            """DELETE FROM camera_asset
               WHERE camera_profile_id IS NULL
                 AND (draft_key IS NULL OR created_at < ?)
                 AND NOT EXISTS (
                   SELECT 1 FROM creative_work w, json_tree(w.camera_config_snapshot_json) jt
                   WHERE w.status IN (1, 3) AND jt.key = 'assetId' AND jt.value = camera_asset.camera_asset_id)
               RETURNING storage_path""",
            listOf(cutoffMs),
        ) { it.getText(0) }
    }
}
