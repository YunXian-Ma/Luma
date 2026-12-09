package com.luma.core.storage

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.luma.core.common.LumaError
import com.luma.core.common.fail

/** 私有存储子目录枚举；写入 SQLite 的路径始终相对于 `filesDir`。 */
enum class StoreDir(val dir: String) {
    ORIGINALS("originals"), OUTPUTS("outputs"), THUMBNAILS("thumbnails"), ASSETS("assets"), TEMP("temp")
}

/**
 * 应用私有文件存储管理器。原图/原片采用只写一次策略：[newFile] 每次都生成唯一文件名，
 * 且从系统选择器导入的媒体会立即复制到这里，而不长期保存临时的 `content://` URI。
 */
class LumaFileStore(private val context: Context) {
    private val root: File get() = context.filesDir

    init {
        // 启动时确保各分类子目录均已创建
        StoreDir.entries.forEach { File(root, it.dir).mkdirs() }
    }

    /** 将相对路径解析为应用私有目录下的 [File] 对象。 */
    fun resolve(relativePath: String): File = File(root, relativePath)

    /** 在指定目录 [dir] 下生成带 UUID 的唯一相对路径。 */
    fun newRelativePath(dir: StoreDir, extension: String, prefix: String = ""): String =
        "${dir.dir}/$prefix${UUID.randomUUID()}.${extension.trimStart('.')}"

    /** 创建新的唯一文件并确保父目录存在，返回 `(相对路径, File)`。 */
    fun newFile(dir: StoreDir, extension: String, prefix: String = ""): Pair<String, File> {
        val rel = newRelativePath(dir, extension, prefix)
        return rel to resolve(rel).also { it.parentFile?.mkdirs() }
    }

    /** 将系统选择器返回的 [uri] 复制到应用私有存储，返回相对路径、MIME 类型与字节大小。 */
    suspend fun importUri(uri: Uri, dir: StoreDir = StoreDir.ORIGINALS): ImportedFile = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri) ?: "application/octet-stream"
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "bin"
        val (rel, file) = newFile(dir, ext, "import_")
        resolver.openInputStream(uri)?.use { input ->
            file.outputStream().use { input.copyTo(it) }
        } ?: fail(LumaError.READ_FAILED)
        ImportedFile(rel, mime, file.length())
    }

    /** 安全删除指定的相对路径文件（忽略空路径与删除异常）。 */
    fun delete(relativePath: String?) {
        if (relativePath.isNullOrBlank()) return
        runCatching { resolve(relativePath).delete() }
    }

    /** 返回最后修改时间早于 [minAgeMs] 毫秒前的所有持久化文件相对路径，供孤儿文件清理使用。 */
    fun storedFiles(minAgeMs: Long): List<String> {
        val cutoff = System.currentTimeMillis() - minAgeMs
        return listOf(StoreDir.ORIGINALS, StoreDir.OUTPUTS, StoreDir.THUMBNAILS, StoreDir.ASSETS).flatMap { dir ->
            File(root, dir.dir).listFiles().orEmpty()
                .filter { it.isFile && it.lastModified() < cutoff }
                .map { "${dir.dir}/${it.name}" }
        }
    }

    /** 清空临时目录 `temp` 中的所有文件。 */
    fun clearTemp() {
        File(root, StoreDir.TEMP.dir).listFiles()?.forEach { it.deleteRecursively() }
    }

    /** 统计各类应用私有文件占用的磁盘字节数。 */
    suspend fun usage(): StorageUsage = withContext(Dispatchers.IO) {
        fun size(dir: StoreDir) = File(root, dir.dir).walkTopDown().filter(File::isFile).sumOf(File::length)
        StorageUsage(
            originals = size(StoreDir.ORIGINALS),
            creations = size(StoreDir.OUTPUTS),
            cameraPacks = size(StoreDir.ASSETS),
            other = size(StoreDir.THUMBNAILS) + size(StoreDir.TEMP) + context.cacheDir.walkTopDown().filter(File::isFile).sumOf(File::length),
        )
    }

    /**
     * 清理临时文件与缓存残留；绝不触碰原片、作品成片或相机资源包。
     * 图片加载器（Coil）自身的磁盘缓存目录交由加载器自行清理，避免在打开状态下破坏缓存索引。
     */
    suspend fun clearCaches() = withContext(Dispatchers.IO) {
        clearTemp()
        context.cacheDir.listFiles()?.filter { it.name != IMAGE_CACHE_DIR }?.forEach { it.deleteRecursively() }
    }

    private companion object {
        /** Coil 在 cacheDir 下的默认磁盘缓存目录名。 */
        const val IMAGE_CACHE_DIR = "image_cache"
    }
}

/** 应用私有存储空间分类统计结果（单位：字节）。 */
data class StorageUsage(val originals: Long, val creations: Long, val cameraPacks: Long, val other: Long) {
    /** 所有分类占用空间总和。 */
    val total: Long get() = originals + creations + cameraPacks + other
}

/** 媒体导入完成后的元信息。 */
data class ImportedFile(val relativePath: String, val mimeType: String, val sizeBytes: Long)
