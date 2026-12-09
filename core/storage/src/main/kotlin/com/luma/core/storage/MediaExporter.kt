package com.luma.core.storage

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.luma.core.common.LumaError
import com.luma.core.common.fail

/** 负责将完成的作品导出到系统公共相册（Pictures/Luma、Movies/Luma）或生成系统分享 Intent。 */
class MediaExporter(private val context: Context) {

    /** 将 [file] 复制到 MediaStore 公共相册；应用私有目录中的源文件保持不变。 */
    suspend fun saveToGallery(file: File, mimeType: String, displayName: String): Uri = withContext(Dispatchers.IO) {
        val isVideo = mimeType.startsWith("video/")
        val collection = if (isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val folder = if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, "$folder/Luma")
                // Android 10+ 写入期间先标记为 pending，避免未写完的条目暴露给系统相册
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(collection, values) ?: fail(LumaError.EXPORT_FAILED)
        try {
            resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
                ?: fail(LumaError.EXPORT_FAILED)
            if (Build.VERSION.SDK_INT >= 29) {
                resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            }
        } catch (e: Exception) {
            // 写入失败时清理残留的 MediaStore 占位记录
            resolver.delete(uri, null, null)
            throw e
        }
        uri
    }

    /** 通过 FileProvider 为应用私有文件生成可跨进程只读分享的 content:// URI。 */
    fun shareUri(file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    /** 构造单文件或多文件分享的系统选择器 Intent。 */
    fun shareIntent(files: List<File>, mimeType: String): Intent {
        val uris = ArrayList(files.map(::shareUri))
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        }
        intent.type = mimeType
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
