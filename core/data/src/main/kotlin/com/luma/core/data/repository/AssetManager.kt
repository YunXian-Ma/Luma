package com.luma.core.data.repository

import android.graphics.Bitmap
import com.luma.core.common.LumaError
import com.luma.core.common.fail
import com.luma.core.database.dao.CameraAssetDao
import com.luma.core.image.BitmapLoader
import com.luma.core.image.workflow.AssetBitmaps
import com.luma.core.storage.LumaFileStore
import java.io.File
import kotlinx.coroutines.runBlocking

private const val UNUSED_DRAFT_MAX_AGE_MS = 24 * 60 * 60 * 1000L

/** 相机工作流静态资源管理器：负责加载内置或下载的贴纸/模板位图，并清理无数据库引用的过期草稿资源文件。 */
class AssetManager(private val dao: CameraAssetDao, private val store: LumaFileStore) : AssetBitmaps {
    /** 因 [AssetBitmaps] 接口非挂起函数且由工作流执行器在后台线程调用，此处通过 runBlocking 同步查询路径并解码位图。 */
    override fun load(assetId: Long, maxSide: Int): Bitmap {
        val path = runBlocking { dao.get(assetId) }?.storagePath ?: fail(LumaError.READ_FAILED)
        val file = store.resolve(path)
        if (!file.exists()) fail(LumaError.READ_FAILED)
        return BitmapLoader.load(file, maxSide)
    }

    /** 解析已生成资源对应的本地文件；若数据库记录已不存在则返回 null。 */
    suspend fun file(assetId: Long): File? = dao.get(assetId)?.let { store.resolve(it.storagePath) }

    /** 清理不再被任何草稿或已保存相机引用的 camera_asset 记录及其磁盘文件；详情见 CameraAssetDao.deleteUnused。 */
    suspend fun cleanUnused(now: Long = System.currentTimeMillis()) {
        dao.deleteUnused(now - UNUSED_DRAFT_MAX_AGE_MS).forEach(store::delete)
    }
}
