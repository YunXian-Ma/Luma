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

/** Where a stored file lives; paths persisted in SQLite are always relative to filesDir. */
enum class StoreDir(val dir: String) {
    ORIGINALS("originals"), OUTPUTS("outputs"), THUMBNAILS("thumbnails"), ASSETS("assets"), TEMP("temp")
}

/**
 * App-private file storage. Originals are write-once: [newFile] never reuses an existing name,
 * and picker imports are copied here instead of keeping temporary content:// URIs.
 */
class LumaFileStore(private val context: Context) {
    private val root: File get() = context.filesDir

    init {
        StoreDir.entries.forEach { File(root, it.dir).mkdirs() }
    }

    fun resolve(relativePath: String): File = File(root, relativePath)

    /** Returns the relative path for a fresh unique file name inside [dir]. */
    fun newRelativePath(dir: StoreDir, extension: String, prefix: String = ""): String =
        "${dir.dir}/$prefix${UUID.randomUUID()}.${extension.trimStart('.')}"

    fun newFile(dir: StoreDir, extension: String, prefix: String = ""): Pair<String, File> {
        val rel = newRelativePath(dir, extension, prefix)
        return rel to resolve(rel).also { it.parentFile?.mkdirs() }
    }

    /** Copies a picker Uri into app-private storage. Returns relative path and mime type. */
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

    fun delete(relativePath: String?) {
        if (relativePath.isNullOrBlank()) return
        runCatching { resolve(relativePath).delete() }
    }

    /** Relative paths of stored files last modified more than [minAgeMs] ago. */
    fun storedFiles(minAgeMs: Long): List<String> {
        val cutoff = System.currentTimeMillis() - minAgeMs
        return listOf(StoreDir.ORIGINALS, StoreDir.OUTPUTS, StoreDir.THUMBNAILS, StoreDir.ASSETS).flatMap { dir ->
            File(root, dir.dir).listFiles().orEmpty()
                .filter { it.isFile && it.lastModified() < cutoff }
                .map { "${dir.dir}/${it.name}" }
        }
    }

    fun clearTemp() {
        File(root, StoreDir.TEMP.dir).listFiles()?.forEach { it.deleteRecursively() }
    }
}

data class ImportedFile(val relativePath: String, val mimeType: String, val sizeBytes: Long)
