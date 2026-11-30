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

internal fun SQLiteConnection.rootOf(setId: Long): Long? =
    queryOne("SELECT root_media_asset_id FROM photo_set WHERE photo_set_id = ?", listOf(setId)) { it.longOrNull(0) }

/** The set's original (if still there) and works, in display order. */
internal fun SQLiteConnection.setItems(setId: Long): List<PhotoSetItem> {
    // The root row may predate set ids (photo_set_id NULL); items must always carry their set.
    val original = rootOf(setId)?.let { mediaById(it) }?.copy(photoSetId = setId)
    val works = query(
        "SELECT $CREATIVE_WORK_COLS FROM creative_work WHERE photo_set_id = ? ORDER BY created_at DESC, creative_work_id DESC",
        listOf(setId),
    ) { it.toCreativeWork() }.map { withAssets(it) }
    return PhotoSetItems.order(original, works)
}

internal fun SQLiteConnection.touchSet(setId: Long) =
    run("UPDATE photo_set SET last_activity_at = $NOW_SQL WHERE photo_set_id = ?", listOf(setId))

/** Re-derives the cached cover; removes the set and its album links once it has no items. */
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
