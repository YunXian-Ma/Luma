package com.luma.core.database.dao

import androidx.sqlite.SQLiteConnection
import com.luma.core.database.LumaDatabase
import com.luma.core.database.mapper.MEDIA_COLS
import com.luma.core.database.mapper.toMedia
import com.luma.core.database.sql.NOW_SQL
import com.luma.core.database.sql.insert
import com.luma.core.database.sql.query
import com.luma.core.database.sql.run
import com.luma.core.database.sql.scalarLong
import com.luma.core.model.album.AlbumRef
import com.luma.core.model.album.AlbumSummary
import com.luma.core.model.album.RecentWindow
import com.luma.core.model.media.MediaAsset
import kotlinx.coroutines.flow.Flow

/** 相册与照片集归档关系的数据访问对象（DAO）。 */
class AlbumDao(private val db: LumaDatabase) {
    /**
     * 按展示顺序观察相册摘要列表：依次为“全部”、“最近”，以及用户自定义相册，
     * 每个摘要包含照片集数量与最多 3 张最新封面图。
     */
    fun observeSummaries(): Flow<List<AlbumSummary>> = db.observe { c ->
        val cutoff = RecentWindow.cutoff(System.currentTimeMillis())
        val all = c.summary(AlbumRef.All, null, "", "")
        val recent = c.summary(AlbumRef.Recent, null, "", "WHERE s.last_activity_at >= ?", listOf(cutoff))
        // 查询用户自建相册（album_origin = 1），并按 sort_order 排序
        val users = c.query("SELECT album_id, name FROM album WHERE album_origin = 1 ORDER BY sort_order, album_id") {
            it.getLong(0) to it.getText(1)
        }.map { (id, name) ->
            c.summary(AlbumRef.User(id), name, "JOIN album_photo_set ap ON ap.photo_set_id = s.photo_set_id", "WHERE ap.album_id = ?", listOf(id))
        }
        listOf(all, recent) + users
    }

    /**
     * 将 [setIds] 中的所有照片集归档到用户相册 [albumId]（同时移除其原有的相册归属）；
     * 若 [albumId] 为 null，则将照片集移出当前所属相册。
     * 当目标相册不存在时不做任何修改并返回 false；不存在的照片集 ID 会被自动跳过。
     */
    suspend fun moveSets(setIds: Set<Long>, albumId: Long?): Boolean = db.write { c ->
        // 校验目标用户相册是否存在
        val target = albumId?.takeIf {
            c.scalarLong("SELECT COUNT(*) FROM album WHERE album_id = ? AND album_origin = 1", listOf(it)) > 0
        }
        if (albumId != null && target == null) return@write false
        setIds.forEach { id ->
            // 先清除该照片集旧的相册关联，保证照片集至多属于一个用户相册
            c.run("DELETE FROM album_photo_set WHERE photo_set_id = ?", listOf(id))
            if (target != null) {
                // 仅当 photo_set 记录确实存在时才插入新的关联关系
                c.run(
                    """INSERT INTO album_photo_set (album_id, photo_set_id, added_at)
                       SELECT ?, ?, $NOW_SQL WHERE EXISTS (SELECT 1 FROM photo_set WHERE photo_set_id = ?)""",
                    listOf(target, id, id),
                )
            }
        }
        true
    }

    /** 统计符合条件的照片集数量并拉取最多 3 张最新封面图构建 [AlbumSummary]。 */
    private fun SQLiteConnection.summary(ref: AlbumRef, name: String?, join: String, where: String, args: List<Any?> = emptyList()): AlbumSummary {
        val count = scalarLong("SELECT COUNT(*) FROM photo_set s $join $where", args).toInt()
        val covers: List<MediaAsset> = query(
            "SELECT ${aliased(MEDIA_COLS, "m")} FROM photo_set s $join " +
                "JOIN media_asset m ON m.media_asset_id = s.cover_media_asset_id $where " +
                "ORDER BY s.last_activity_at DESC, s.photo_set_id DESC LIMIT 3",
            args,
        ) { it.toMedia() }
        return AlbumSummary(ref, name, count, covers)
    }

    /** 新建用户相册，排序权重排在现有用户相册末尾，返回新建相册 ID。 */
    suspend fun insertUser(name: String): Long = db.write { c ->
        val order = c.scalarLong("SELECT COALESCE(MAX(sort_order), 0) + 10 FROM album WHERE album_origin = 1")
        c.insert("INSERT INTO album (album_origin, name, sort_order) VALUES (1, ?, ?)", listOf(name, order))
    }

    /** 重命名指定的用户相册（不影响系统内置相册）。 */
    suspend fun rename(albumId: Long, name: String) = db.write { c ->
        c.run("UPDATE album SET name = ? WHERE album_id = ? AND album_origin = 1", listOf(name, albumId))
    }

    /** 删除用户相册及其归属关联记录；照片集本身会被保留。 */
    suspend fun deleteUser(albumId: Long) = db.write { c ->
        c.run(
            "DELETE FROM album_photo_set WHERE album_id IN (SELECT album_id FROM album WHERE album_id = ? AND album_origin = 1)",
            listOf(albumId),
        )
        c.run("DELETE FROM album WHERE album_id = ? AND album_origin = 1", listOf(albumId))
    }
}
