package com.luma.core.database.dao

import androidx.sqlite.SQLiteConnection
import com.luma.core.database.mapper.CREATIVE_WORK_COLS
import com.luma.core.database.mapper.MEDIA_COLS
import com.luma.core.database.mapper.toCreativeWork
import com.luma.core.database.mapper.toMedia
import com.luma.core.database.sql.query
import com.luma.core.database.sql.queryOne
import com.luma.core.model.media.MediaAsset
import com.luma.core.model.work.AssetRole
import com.luma.core.model.work.CreativeWork
import com.luma.core.model.work.WorkWithAssets

private val PREFIXED_MEDIA_COLS = MEDIA_COLS.split(", ").joinToString(", ") { "m.$it" }

internal fun SQLiteConnection.assetsOf(workId: Long, role: AssetRole): List<MediaAsset> = query(
    """SELECT $PREFIXED_MEDIA_COLS
       FROM creative_work_asset l JOIN media_asset m ON m.media_asset_id = l.media_asset_id
       WHERE l.creative_work_id = ? AND l.asset_role = ? ORDER BY l.position""",
    listOf(workId, role.code),
) { it.toMedia() }

internal fun SQLiteConnection.withAssets(w: CreativeWork) =
    WorkWithAssets(w, assetsOf(w.id, AssetRole.INPUT), assetsOf(w.id, AssetRole.OUTPUT))

internal fun SQLiteConnection.workById(id: Long): WorkWithAssets? =
    queryOne("SELECT $CREATIVE_WORK_COLS FROM creative_work WHERE creative_work_id = ?", listOf(id)) { it.toCreativeWork() }
        ?.let { withAssets(it) }

internal fun SQLiteConnection.mediaById(id: Long): MediaAsset? =
    queryOne("SELECT $MEDIA_COLS FROM media_asset WHERE media_asset_id = ?", listOf(id)) { it.toMedia() }
