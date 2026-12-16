package com.luma.core.database.dao

import com.luma.core.database.mapper.CREATIVE_WORK_COLS
import com.luma.core.database.mapper.toCreativeWork
import com.luma.core.database.sql.longOrNull
import com.luma.core.model.work.AssetRole
import com.luma.core.model.work.WorkWithAssets
import com.luma.core.database.LumaDatabase
import com.luma.core.database.mapper.MEDIA_COLS
import com.luma.core.database.mapper.PHOTO_SET_COLS
import com.luma.core.database.mapper.toMedia
import com.luma.core.database.mapper.toPhotoSet
import com.luma.core.database.sql.insert
import com.luma.core.database.sql.query
import com.luma.core.database.sql.run
import com.luma.core.database.sql.textOrNull
import com.luma.core.model.album.AlbumRef
import com.luma.core.model.album.RecentWindow
import com.luma.core.model.media.MediaAsset
import com.luma.core.model.photoset.Moment
import com.luma.core.model.photoset.PhotoSetItem
import com.luma.core.model.photoset.PhotoSetItems
import com.luma.core.model.photoset.PhotoSetSummary
import kotlinx.coroutines.flow.Flow

/** 照片集（`photo_set`）及其内容项的数据访问对象（DAO）。 */
class PhotoSetDao(private val db: LumaDatabase) {
    /** 观察指定照片集内的所有条目（原图与创作作品），按展示顺序排列。 */
    fun observeItems(setId: Long): Flow<List<PhotoSetItem>> = db.observe { it.setItems(setId) }

    /** 观察“瞬间”视图所需的全部照片集摘要，取每个照片集中最新的一张静态图片作为代表。 */
    fun observeMoments(): Flow<List<Moment>> = db.observe { c ->
        c.query(
            """SELECT s.photo_set_id, COALESCE(latest.captured_at, latest.created_at, s.created_at),
                      COALESCE(latest.thumbnail_path, latest.storage_path)
               FROM photo_set s
               LEFT JOIN media_asset latest ON latest.media_asset_id = (
                 SELECT newest.media_asset_id FROM media_asset newest
                 WHERE newest.photo_set_id = s.photo_set_id AND newest.media_kind = 1
                 ORDER BY COALESCE(newest.captured_at, newest.created_at) DESC, newest.media_asset_id DESC
                 LIMIT 1
               )""",
        ) { Moment(it.getLong(0), it.getLong(1), it.textOrNull(2)) }
    }

    /** 轻量索引供滚动定位和跨页全选使用。 */
    fun observeMembership(ref: AlbumRef): Flow<List<Pair<Long, Long?>>> = db.observe { c ->
        val (filter, args) = when (ref) {
            AlbumRef.All -> "" to emptyList()
            AlbumRef.Recent -> "WHERE s.last_activity_at >= ?" to listOf(RecentWindow.cutoff(System.currentTimeMillis()))
            is AlbumRef.User -> "WHERE m.album_id = ?" to listOf(ref.id)
        }
        c.query(
            """SELECT s.photo_set_id, m.album_id FROM photo_set s
               LEFT JOIN album_photo_set m ON m.photo_set_id = s.photo_set_id
               $filter ORDER BY s.last_activity_at DESC, s.photo_set_id DESC""",
            args,
        ) { it.getLong(0) to it.longOrNull(1) }
    }

    /** 每批最多读取屏幕附近的照片集，沿用详情页的排序和封面选择规则。 */
    fun observeSummaries(ids: List<Long>): Flow<Map<Long, PhotoSetSummary>> = db.observe { c ->
        if (ids.isEmpty()) return@observe emptyMap()
        val marks = ids.joinToString(",") { "?" }
        val sets = c.query(
            """SELECT ${aliased(PHOTO_SET_COLS, "s")}, a.album_id FROM photo_set s
               LEFT JOIN album_photo_set a ON a.photo_set_id = s.photo_set_id
               WHERE s.photo_set_id IN ($marks)""", ids,
        ) { it.toPhotoSet() to it.longOrNull(5) }
        val originals = c.query(
            """SELECT s.photo_set_id, ${aliased(MEDIA_COLS, "m")} FROM photo_set s
               JOIN media_asset m ON m.media_asset_id = s.root_media_asset_id
               WHERE s.photo_set_id IN ($marks)""", ids,
        ) { it.getLong(0) to it.toMedia(1).copy(photoSetId = it.getLong(0)) }.toMap()
        val works = c.query(
            "SELECT $CREATIVE_WORK_COLS FROM creative_work WHERE photo_set_id IN ($marks)", ids,
        ) { it.toCreativeWork() }.groupBy { it.photoSetId }
        val links = c.query(
            """SELECT l.creative_work_id, l.asset_role, ${aliased(MEDIA_COLS, "m")}
               FROM creative_work w JOIN creative_work_asset l USING (creative_work_id)
               JOIN media_asset m USING (media_asset_id) WHERE w.photo_set_id IN ($marks)
               ORDER BY l.creative_work_id, l.asset_role, l.position""", ids,
        ) { (it.getLong(0) to it.getLong(1).toInt()) to it.toMedia(2) }
            .groupBy({ it.first }, { it.second })
        sets.associate { (set, albumId) ->
            val creations = works[set.id].orEmpty().map { work ->
                WorkWithAssets(work, links[work.id to AssetRole.INPUT.code].orEmpty(), links[work.id to AssetRole.OUTPUT.code].orEmpty())
            }
            val items = PhotoSetItems.order(originals[set.id], creations)
            set.id to PhotoSetItems.summarize(set, items).copy(albumId = albumId)
        }
    }

    /** 查询指定照片集集合的封面媒体资产，按最新活跃时间倒序排列；无封面的照片集将被跳过。 */
    suspend fun coverAssets(ids: Set<Long>): List<MediaAsset> {
        if (ids.isEmpty()) return emptyList()
        val marks = ids.joinToString(",") { "?" }
        return db.read { c ->
            c.query(
                "SELECT ${aliased(MEDIA_COLS, "m")} FROM photo_set s JOIN media_asset m ON m.media_asset_id = s.cover_media_asset_id " +
                    "WHERE s.photo_set_id IN ($marks) ORDER BY s.last_activity_at DESC, s.photo_set_id DESC",
                ids.toList(),
            ) { it.toMedia() }
        }
    }

    /** 以新保存的原图 [assetId] 为根节点创建一个照片集，并回填原图的 `photo_set_id`。 */
    suspend fun createForOriginal(assetId: Long): Long = db.write { c ->
        val id = c.insert("INSERT INTO photo_set (root_media_asset_id, cover_media_asset_id) VALUES (?, ?)", listOf(assetId, assetId))
        c.run("UPDATE media_asset SET photo_set_id = ? WHERE media_asset_id = ?", listOf(id, assetId))
        id
    }

    /** 仅删除照片集的原图；基于该原图创作的作品仍保留在照片集中。返回需要删除磁盘文件的原图资产。 */
    suspend fun deleteOriginal(setId: Long): MediaAsset? = db.write { c ->
        val rootId = c.rootOf(setId) ?: return@write null
        val asset = c.mediaById(rootId)
        c.run("DELETE FROM creative_work_asset WHERE media_asset_id = ?", listOf(rootId))
        c.run("DELETE FROM media_asset WHERE media_asset_id = ?", listOf(rootId))
        c.run("UPDATE photo_set SET root_media_asset_id = NULL WHERE photo_set_id = ?", listOf(setId))
        // 重新计算封面；若照片集中已无任何条目，refreshSet 会顺带清理空照片集
        c.refreshSet(setId)
        asset
    }

    /** 删除整个照片集（包括原图、所有创作任务、输出资产以及相册关联）。返回需清理磁盘文件的资产列表。 */
    suspend fun deleteSet(setId: Long): List<MediaAsset> = db.write { c ->
        val assets = c.query("SELECT $MEDIA_COLS FROM media_asset WHERE photo_set_id = ?", listOf(setId)) { it.toMedia() }
        // 清理所有关联表记录，确保不留孤立引用
        c.run(
            "DELETE FROM creative_work_asset WHERE creative_work_id IN (SELECT creative_work_id FROM creative_work WHERE photo_set_id = ?)",
            listOf(setId),
        )
        c.run(
            "DELETE FROM creative_work_asset WHERE media_asset_id IN (SELECT media_asset_id FROM media_asset WHERE photo_set_id = ?)",
            listOf(setId),
        )
        c.run("DELETE FROM creative_work WHERE photo_set_id = ?", listOf(setId))
        c.run("DELETE FROM media_asset WHERE photo_set_id = ?", listOf(setId))
        c.run("DELETE FROM album_photo_set WHERE photo_set_id = ?", listOf(setId))
        c.run("DELETE FROM photo_set WHERE photo_set_id = ?", listOf(setId))
        assets
    }
}
