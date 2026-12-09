package com.luma.core.database.dao

import androidx.sqlite.SQLiteConnection
import com.luma.core.database.mapper.CREATIVE_WORK_COLS
import com.luma.core.database.mapper.toCreativeWork
import com.luma.core.database.sql.NOW_SQL
import com.luma.core.database.sql.longOrNull
import com.luma.core.database.sql.query
import com.luma.core.database.sql.queryOne
import com.luma.core.database.sql.run
import com.luma.core.model.photoset.PhotoSetItem
import com.luma.core.model.photoset.PhotoSetItems

/** 查询指定照片集的原图媒体资产 ID（若原图已被删除则返回 null）。 */
internal fun SQLiteConnection.rootOf(setId: Long): Long? =
    queryOne("SELECT root_media_asset_id FROM photo_set WHERE photo_set_id = ?", listOf(setId)) { it.longOrNull(0) }

/** 按展示顺序返回照片集的原图（若仍存在）及所有创作作品。 */
internal fun SQLiteConnection.setItems(setId: Long): List<PhotoSetItem> {
    // 早期原图记录的 photo_set_id 可能为 NULL，这里显式补齐所属照片集 ID
    val original = rootOf(setId)?.let { mediaById(it) }?.copy(photoSetId = setId)
    val works = query(
        "SELECT $CREATIVE_WORK_COLS FROM creative_work WHERE photo_set_id = ? ORDER BY created_at DESC, creative_work_id DESC",
        listOf(setId),
    ) { it.toCreativeWork() }.map { withAssets(it) }
    return PhotoSetItems.order(original, works)
}

/** 将照片集的 `last_activity_at` 更新为当前时间，使其在列表中置顶。 */
internal fun SQLiteConnection.touchSet(setId: Long) =
    run("UPDATE photo_set SET last_activity_at = $NOW_SQL WHERE photo_set_id = ?", listOf(setId))

/** 重新推导照片集的缓存封面；当照片集中已无任何条目时，连同相册关联一并删除该照片集。 */
internal fun SQLiteConnection.refreshSet(setId: Long) {
    val items = setItems(setId)
    if (items.isEmpty()) {
        run("DELETE FROM album_photo_set WHERE photo_set_id = ?", listOf(setId))
        run("DELETE FROM photo_set WHERE photo_set_id = ?", listOf(setId))
        return
    }
    val cover = PhotoSetItems.primaryAsset(items.first())?.id
    run("UPDATE photo_set SET cover_media_asset_id = ? WHERE photo_set_id = ?", listOf(cover, setId))
}
