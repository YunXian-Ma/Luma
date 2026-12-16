package com.luma.app

import android.content.Context
import com.luma.core.common.LumaError
import com.luma.core.common.LumaException
import com.luma.core.common.LumaResult
import com.luma.core.common.ensure
import com.luma.core.common.fail
import com.luma.core.data.processor.AIReferencePromptSource
import com.luma.core.image.BitmapLoader
import com.luma.core.model.camera.AssetKind
import com.luma.core.model.camera.CameraAsset
import com.luma.core.storage.LumaFileStore
import com.luma.core.storage.StoreDir
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 相机资源包（ZIP 压缩包）输入流提供接口。 */
internal fun interface CameraResourcePackSource {
    suspend fun open(cameraKey: String): InputStream
}

/** 从应用内置 `assets/camera-packs/<cameraKey>.zip` 读取相机资源包的本地 Mock 实现。 */
internal class MockCameraResourcePackSource(
    private val context: Context,
) : CameraResourcePackSource {
    override suspend fun open(cameraKey: String): InputStream = withContext(Dispatchers.IO) {
        ensure(CAMERA_KEY_PATTERN.matches(cameraKey), LumaError.ASSET_FAILED)
        context.assets.open("camera-packs/$cameraKey.zip")
    }

    private companion object {
        val CAMERA_KEY_PATTERN = Regex("[a-z0-9-]+")
    }
}

/** 从已安装的资源包目录读取 AI 相机参考提示词（`prompt.md`）的数据源实现。 */
internal class CameraPackPromptSource(
    private val store: LumaFileStore,
) : AIReferencePromptSource {
    override fun promptFor(assetId: Long): String? {
        if (assetId <= 0) return null
        val file = store.resolve(promptPath(assetId))
        if (!file.isFile) return null
        return file.readText(Charsets.UTF_8).trim().takeIf(String::isNotBlank)
    }

    override fun promptForPack(cameraKey: String): String? {
        if (!CAMERA_KEY_PATTERN.matches(cameraKey)) return null
        val file = store.resolve(promptPackPath(cameraKey))
        if (!file.isFile) return null
        return file.readText(Charsets.UTF_8).trim().takeIf(String::isNotBlank)
    }

    private companion object {
        val CAMERA_KEY_PATTERN = Regex("[a-z0-9-]+")
        fun promptPath(assetId: Long) = "assets/camera-pack-prompts/$assetId.md"
        fun promptPackPath(cameraKey: String) = "assets/camera-pack-prompts/$cameraKey.md"
    }
}

/**
 * 相机资源包安装器：负责校验 ZIP 归档安全性、条目完整性、图片尺寸/容器签名与提示词文件，
 * 并通过临时文件原子重命名将其安装到应用私有存储目录。
 */
internal class CameraResourcePackInstaller(
    private val source: CameraResourcePackSource,
    private val store: LumaFileStore,
    private val assetLookup: suspend (String) -> CameraAsset?,
) {
    /** 安装指定 [cameraKey] 的相机资源包，并将异常收敛为 [LumaResult]。 */
    suspend fun install(cameraKey: String): LumaResult<Unit> = try {
        withContext(Dispatchers.IO) {
            installOrThrow(cameraKey)
        }
        LumaResult.Ok(Unit)
    } catch (exception: LumaException) {
        LumaResult.Err(exception.error, exception)
    } catch (exception: IOException) {
        LumaResult.Err(LumaError.ASSET_FAILED, exception)
    }

    /** 刷新重新安装已解锁的资源包；单个资源包损坏不会阻断其余包的更新。 */
    suspend fun refreshInstalled(cameraKeys: List<String>) {
        cameraKeys.forEach { install(it) }
    }

    private suspend fun installOrThrow(cameraKey: String) {
        ensure(CAMERA_KEY_PATTERN.matches(cameraKey), LumaError.ASSET_FAILED)
        val asset = assetLookup(cameraKey)
        if (asset == null) {
            installPromptOnlyPack(cameraKey)
            return
        }
        ensure(
            asset.cameraProfileId != null &&
                asset.adapterKey == RESOURCE_PACK_ADAPTER &&
                asset.width in 1..MAX_IMAGE_DIMENSION &&
                asset.height in 1..MAX_IMAGE_DIMENSION &&
                isSafeStoragePath(asset.storagePath),
            LumaError.ASSET_FAILED,
        )

        val entries = readArchive(source.open(cameraKey))
        val validEntries = when (asset.kind) {
            AssetKind.AI_REFERENCE ->
                entries.keys == AI_PACKAGE_REQUIRED_ENTRIES || entries.keys == AI_PACKAGE_ENTRIES
            AssetKind.BACKGROUND -> entries.keys == STICKER_PACKAGE_ENTRIES
            else -> fail(LumaError.ASSET_FAILED)
        }
        ensure(validEntries, LumaError.ASSET_FAILED)
        val prompt = if (asset.kind == AssetKind.AI_REFERENCE) {
            entries["prompt.md"]?.let { bytes ->
                ensure(bytes.size <= MAX_PROMPT_BYTES, LumaError.ASSET_FAILED)
                bytes.toString(Charsets.UTF_8).trim().also {
                    ensure(it.isNotBlank(), LumaError.ASSET_FAILED)
                }
            }
        } else {
            null
        }

        val imageName = if (asset.kind == AssetKind.AI_REFERENCE) "reference.png" else "background.jpg"
        val imageExtension = if (asset.kind == AssetKind.AI_REFERENCE) ".png" else ".jpg"
        ensure(asset.storagePath.endsWith(imageExtension), LumaError.ASSET_FAILED)
        installFile(asset.storagePath, entries.getValue(imageName), asset.width to asset.height)

        if (asset.kind == AssetKind.AI_REFERENCE) {
            if (prompt == null) {
                deletePromptSidecar(asset.id)
            } else {
                installFile(promptPath(asset.id), prompt.toByteArray(Charsets.UTF_8), expectedDimensions = null)
            }
        }
    }

    /** 纯提示词类 AI 相机没有 `camera_asset` 数据库记录或模板图，其 ZIP 内仅包含 `prompt.md`。 */
    private suspend fun installPromptOnlyPack(cameraKey: String) {
        val entries = readArchive(source.open(cameraKey))
        ensure(entries.keys == PROMPT_ONLY_PACKAGE_ENTRIES, LumaError.ASSET_FAILED)
        val bytes = entries.getValue("prompt.md")
        ensure(bytes.size <= MAX_PROMPT_BYTES, LumaError.ASSET_FAILED)
        val prompt = bytes.toString(Charsets.UTF_8).trim()
        ensure(prompt.isNotBlank(), LumaError.ASSET_FAILED)
        installFile(promptPackPath(cameraKey), prompt.toByteArray(Charsets.UTF_8), expectedDimensions = null)
    }

    /** 读取并解压 ZIP 流，同时强制校验条目数量、路径遍历与解压总大小上限（防 Zip 炸弹）。 */
    private fun readArchive(input: InputStream): Map<String, ByteArray> {
        val entries = linkedMapOf<String, ByteArray>()
        var totalBytes = 0
        ZipInputStream(input).use { archive ->
            var entryCount = 0
            var entry = archive.nextEntry
            while (entry != null) {
                entryCount++
                ensure(entryCount <= MAX_ARCHIVE_ENTRIES && !entry.isDirectory, LumaError.ASSET_FAILED)
                ensure(isSafeEntryName(entry.name) && entry.name !in entries, LumaError.ASSET_FAILED)
                val bytes = ByteArrayOutputStream().use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var entryBytes = 0
                    while (true) {
                        val count = archive.read(buffer)
                        if (count < 0) break
                        if (count == 0) continue
                        entryBytes += count
                        totalBytes += count
                        ensure(
                            entryBytes <= MAX_RESOURCE_BYTES && totalBytes <= MAX_PACK_BYTES,
                            LumaError.ASSET_FAILED,
                        )
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                }
                entries[entry.name] = bytes
                archive.closeEntry()
                entry = archive.nextEntry
            }
        }
        return entries
    }

    /**
     * 先写入临时文件并校验图片头尾签名、宽高与可解码性；
     * 若目标文件字节完全一致则跳过覆盖，否则原子替换目标路径。
     */
    private fun installFile(
        relativePath: String,
        bytes: ByteArray,
        expectedDimensions: Pair<Int, Int>?,
    ) {
        ensure(isSafeStoragePath(relativePath), LumaError.ASSET_FAILED)
        val target = store.resolve(relativePath)
        val extension = relativePath.substringAfterLast('.')
        val (temporaryPath, temporaryFile) = store.newFile(StoreDir.TEMP, extension, "camera_pack_")
        try {
            temporaryFile.outputStream().use { output -> output.write(bytes) }
            if (expectedDimensions != null) {
                ensure(isCompleteImageContainer(bytes, relativePath), LumaError.DECODE_FAILED)
                val decoded = try {
                    ensure(BitmapLoader.bounds(temporaryFile) == expectedDimensions, LumaError.DECODE_FAILED)
                    BitmapLoader.load(temporaryFile, maxSide = IMAGE_DECODE_MAX_SIDE)
                } catch (exception: RuntimeException) {
                    throw LumaException(LumaError.DECODE_FAILED, exception)
                }
                decoded.recycle()
            }
            if (target.isFile &&
                target.length() == bytes.size.toLong() &&
                target.inputStream().use { it.readBytes().contentEquals(bytes) }
            ) return

            ensure(target.parentFile?.let { it.exists() || it.mkdirs() } == true, LumaError.ASSET_FAILED)
            if (target.exists()) ensure(target.delete(), LumaError.ASSET_FAILED)
            ensure(temporaryFile.renameTo(target), LumaError.ASSET_FAILED)
        } finally {
            store.delete(temporaryPath)
        }
    }

    private fun isSafeEntryName(name: String): Boolean =
        name.isNotBlank() &&
            '/' !in name &&
            '\\' !in name &&
            name != "." &&
            name != ".."

    private fun isSafeStoragePath(path: String): Boolean =
        path.startsWith(ASSET_PATH_PREFIX) &&
            '\\' !in path &&
            path.split('/').all { it.isNotBlank() && it != "." && it != ".." }

    private fun isCompleteImageContainer(bytes: ByteArray, path: String): Boolean =
        when (path.substringAfterLast('.')) {
            "jpg", "jpeg" -> bytes.startsWith(JPEG_START) && bytes.endsWith(JPEG_END)
            "png" -> bytes.startsWith(PNG_SIGNATURE) && bytes.endsWith(PNG_IEND_CHUNK)
            else -> false
        }

    private fun ByteArray.startsWith(prefix: ByteArray): Boolean =
        size >= prefix.size && prefix.indices.all { this[it] == prefix[it] }

    private fun ByteArray.endsWith(suffix: ByteArray): Boolean =
        size >= suffix.size && suffix.indices.all { this[size - suffix.size + it] == suffix[it] }

    private fun promptPath(assetId: Long): String = "${PROMPT_DIRECTORY}/$assetId.md"
    private fun promptPackPath(cameraKey: String): String = "${PROMPT_DIRECTORY}/$cameraKey.md"

    private fun deletePromptSidecar(assetId: Long) {
        val file = store.resolve(promptPath(assetId))
        ensure(!file.exists() || file.delete(), LumaError.ASSET_FAILED)
    }

    private companion object {
        const val RESOURCE_PACK_ADAPTER = "resource_pack"
        const val ASSET_PATH_PREFIX = "assets/"
        const val PROMPT_DIRECTORY = "assets/camera-pack-prompts"
        const val MAX_ARCHIVE_ENTRIES = 3
        const val MAX_RESOURCE_BYTES = 32 * 1024 * 1024
        const val MAX_PACK_BYTES = 64 * 1024 * 1024
        const val MAX_PROMPT_BYTES = 128 * 1024
        const val MAX_IMAGE_DIMENSION = 8192
        const val IMAGE_DECODE_MAX_SIDE = 2048
        val CAMERA_KEY_PATTERN = Regex("[a-z0-9-]+")
        val AI_PACKAGE_REQUIRED_ENTRIES = setOf("reference.png")
        val AI_PACKAGE_ENTRIES = setOf("reference.png", "prompt.md")
        val PROMPT_ONLY_PACKAGE_ENTRIES = setOf("prompt.md")
        val STICKER_PACKAGE_ENTRIES = setOf("background.jpg")
        val JPEG_START = byteArrayOf(0xFF.toByte(), 0xD8.toByte())
        val JPEG_END = byteArrayOf(0xFF.toByte(), 0xD9.toByte())
        val PNG_SIGNATURE = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
        )
        val PNG_IEND_CHUNK = byteArrayOf(
            0x00, 0x00, 0x00, 0x00, 0x49, 0x45, 0x4E, 0x44, 0xAE.toByte(), 0x42, 0x60, 0x82.toByte(),
        )
    }
}
