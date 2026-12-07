package com.luma.app

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import com.luma.core.common.LumaError
import com.luma.core.common.LumaResult
import com.luma.core.data.repository.CameraPackUnlocker
import com.luma.core.image.BitmapLoader
import com.luma.core.model.camera.AssetKind
import com.luma.core.model.camera.CameraKind
import com.luma.core.model.camera.CameraAsset
import com.luma.core.model.camera.CameraProfile
import com.luma.core.storage.LumaFileStore
import com.luma.core.storage.StoreDir
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class CameraResourcePackInstallerTest {
    @Test
    fun installsOnlyRequestedAiPackAndLoadsItsPrompt() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val store = LumaFileStore(isolatedContext(context))
        val asset = resourceMetadata.getValue("ai-neon-city")
        val imageBytes = cameraPack(context, "ai-neon-city").getValue("reference.png")
        val installer = installer(context, store)

        val result = installer.install("ai-neon-city")

        assertTrue("AI pack should install", result is LumaResult.Ok)
        val image = store.resolve(asset.storagePath)
        assertEquals(imageBytes.size.toLong(), image.length())
        assertEquals(asset.width to asset.height, BitmapLoader.bounds(image))
        assertTrue(CameraPackPromptSource(store).promptFor(asset.id).orEmpty().contains("目标角色"))
        assertFalse(store.resolve(resourceMetadata.getValue("sticker-summer-sky").storagePath).exists())
    }

    @Test
    fun installsPromptOnlyAnimationPackWithoutAReferenceImageAsset() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val store = LumaFileStore(isolatedContext(context))

        val result = installer(context, store).install("ai-meme-loop-20")

        assertTrue("Prompt-only animation pack should install", result is LumaResult.Ok)
        assertTrue(
            CameraPackPromptSource(store).promptForPack("ai-meme-loop-20").orEmpty()
                .contains("打工人"),
        )
        assertFalse(store.resolve("assets/ai_reference_meme_loop_20.png").exists())

        val calmResult = installer(context, store).install("ai-meme-calm-loop-30")
        assertTrue("30-frame prompt-only pack should install", calmResult is LumaResult.Ok)
        assertTrue(
            CameraPackPromptSource(store).promptForPack("ai-meme-calm-loop-30").orEmpty()
                .contains("游刃有余"),
        )
    }

    @Test
    fun installsOnlyRequestedStickerBackgroundWithoutPrompt() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val store = LumaFileStore(isolatedContext(context))
        val asset = resourceMetadata.getValue("sticker-summer-sky")
        val installer = installer(context, store)

        val result = installer.install("sticker-summer-sky")

        assertTrue("Sticker pack should install", result is LumaResult.Ok)
        assertEquals(asset.width to asset.height, BitmapLoader.bounds(store.resolve(asset.storagePath)))
        assertFalse(store.resolve(resourceMetadata.getValue("ai-neon-city").storagePath).exists())
        assertFalse(store.resolve(promptPath(resourceMetadata.getValue("ai-neon-city").id)).exists())
        assertEquals(null, CameraPackPromptSource(store).promptFor(resourceMetadata.getValue("sticker-summer-sky").id))
    }

    @Test
    fun installedPromptSidecarIsNotSelectedAsAnOrphan() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val store = LumaFileStore(isolatedContext(context))
        val result = installer(context, store).install("ai-neon-city")
        val promptPath = promptPath(resourceMetadata.getValue("ai-neon-city").id)
        val prompt = store.resolve(promptPath)

        assertTrue(result is LumaResult.Ok)
        assertTrue(prompt.isFile)
        assertTrue(prompt.setLastModified(System.currentTimeMillis() - 3_600_001))
        assertFalse(store.storedFiles(minAgeMs = 3_600_000).contains(promptPath))
        assertTrue(CameraPackPromptSource(store).promptFor(1004L).orEmpty().contains("目标角色"))
    }

    @Test
    fun refreshReinstallsUnlockedPacksAndSkipsBrokenOnes() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val store = LumaFileStore(isolatedContext(context))
        val asset = resourceMetadata.getValue("ai-wanted-poster")

        installer(context, store).refreshInstalled(listOf("not-a-pack", "ai-wanted-poster"))

        assertEquals(asset.width to asset.height, BitmapLoader.bounds(store.resolve(asset.storagePath)))
        assertTrue(CameraPackPromptSource(store).promptFor(asset.id).orEmpty().contains("WANTED"))
    }

    @Test
    fun rejectsLegacyManifestPackage() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val store = LumaFileStore(isolatedContext(context))
        val legacyArchive = legacyManifestArchive(context, resourceMetadata.getValue("ai-neon-city"))
        val installer = installer(context, store, CameraResourcePackSource { _ ->
            ByteArrayInputStream(legacyArchive)
        })

        val result = installer.install("ai-neon-city")

        assertEquals(LumaError.ASSET_FAILED, (result as LumaResult.Err).error)
    }

    @Test
    fun templatePackMayOmitPromptAndRemovesAnOldPromptSidecar() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val store = LumaFileStore(isolatedContext(context))
        val asset = resourceMetadata.getValue("ai-neon-city")
        val oldPrompt = store.resolve(promptPath(asset.id)).apply {
            parentFile?.mkdirs()
            writeText("stale prompt")
        }
        val reference = cameraPack(context, "ai-neon-city").getValue("reference.png")
        val installer = installer(context, store, CameraResourcePackSource { _ ->
            ByteArrayInputStream(zipArchive(mapOf("reference.png" to reference)))
        })

        val result = installer.install("ai-neon-city")

        assertTrue("Reference-only AI pack should install", result is LumaResult.Ok)
        assertEquals(asset.width to asset.height, BitmapLoader.bounds(store.resolve(asset.storagePath)))
        assertFalse(oldPrompt.exists())
    }

    @Test
    fun blankAiPromptDoesNotUnlockCamera() = runBlocking {
        assertInvalidPromptDoesNotUnlock(prompt = " \n\t".toByteArray())
    }

    @Test
    fun rejectsUnexpectedEntriesAndInvalidImages() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val metadata = resourceMetadata.getValue("ai-neon-city")
        val store = LumaFileStore(isolatedContext(context))
        val invalidImage = zipArchive(
            mapOf(
                "reference.png" to byteArrayOf(1, 2, 3),
                "prompt.md" to "prompt".toByteArray(),
            ),
        )
        val invalidImageInstaller = installer(context, store, CameraResourcePackSource { _ ->
            ByteArrayInputStream(invalidImage)
        })

        val invalidImageResult = invalidImageInstaller.install("ai-neon-city")

        assertEquals(LumaError.DECODE_FAILED, (invalidImageResult as LumaResult.Err).error)

        val validReference = cameraPack(context, "ai-neon-city").getValue("reference.png")
        val unexpectedEntry = zipArchive(
            mapOf(
                "reference.png" to validReference,
                "prompt.md" to "prompt".toByteArray(),
                "background.jpg" to byteArrayOf(1),
            ),
        )
        val unexpectedEntryInstaller = installer(context, store, CameraResourcePackSource { _ ->
            ByteArrayInputStream(unexpectedEntry)
        })

        val unexpectedEntryResult = unexpectedEntryInstaller.install("ai-neon-city")

        assertEquals(LumaError.ASSET_FAILED, (unexpectedEntryResult as LumaResult.Err).error)
        assertFalse(store.resolve(metadata.storagePath).exists())
    }

    @Test
    fun rejectsTruncatedImageWithReadableDimensions() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val store = LumaFileStore(isolatedContext(context))
        val asset = resourceMetadata.getValue("sticker-summer-sky")
        val validBackground = cameraPack(context, "sticker-summer-sky").getValue("background.jpg")
        val truncatedBackground = validBackground.copyOf(validBackground.size / 2)
        val (temporaryPath, temporaryFile) = store.newFile(StoreDir.TEMP, "jpg")
        temporaryFile.writeBytes(truncatedBackground)
        assertEquals(asset.width to asset.height, BitmapLoader.bounds(temporaryFile))
        store.delete(temporaryPath)
        val archive = zipArchive(
            mapOf("background.jpg" to truncatedBackground),
        )
        val installer = installer(context, store, CameraResourcePackSource { _ ->
            ByteArrayInputStream(archive)
        })

        val result = installer.install("sticker-summer-sky")

        assertTrue(result is LumaResult.Err)
        assertEquals(LumaError.DECODE_FAILED, (result as LumaResult.Err).error)
        assertFalse(store.resolve(asset.storagePath).exists())
    }

    private suspend fun assertInvalidPromptDoesNotUnlock(prompt: ByteArray) {
        val context = RuntimeEnvironment.getApplication()
        val store = LumaFileStore(isolatedContext(context))
        val entries = mapOf(
            "reference.png" to cameraPack(context, "ai-neon-city").getValue("reference.png"),
            "prompt.md" to prompt,
        )
        val installer = installer(context, store, CameraResourcePackSource { _ ->
            ByteArrayInputStream(zipArchive(entries))
        })
        var unlockCalls = 0
        val unlocker = CameraPackUnlocker(
            installPack = installer::install,
            markUnlocked = {
                unlockCalls++
                LumaResult.Ok(Unit)
            },
        )

        val result = unlocker.unlock(aiCamera())

        assertTrue(result is LumaResult.Err)
        assertEquals(LumaError.ASSET_FAILED, (result as LumaResult.Err).error)
        assertEquals(0, unlockCalls)
    }

    private fun installer(
        context: Context,
        store: LumaFileStore,
        source: CameraResourcePackSource = CameraResourcePackSource { cameraKey ->
            context.assets.open("camera-packs/$cameraKey.zip")
        },
    ) = CameraResourcePackInstaller(
        source = source,
        store = store,
        assetLookup = { cameraKey -> resourceMetadata[cameraKey] },
    )

    private fun cameraPack(context: Context, cameraKey: String): Map<String, ByteArray> =
        ZipInputStream(ByteArrayInputStream(context.assets.open("camera-packs/$cameraKey.zip").use { it.readBytes() })).use { zip ->
            buildMap {
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (!entry.isDirectory) put(entry.name, zip.readBytes())
                    zip.closeEntry()
                }
            }
        }

    private fun legacyManifestArchive(context: Context, asset: CameraAsset): ByteArray {
        val image = cameraPack(context, "ai-neon-city").getValue("reference.png")
        val resource = JSONObject()
            .put("assetId", asset.id)
            .put("cameraKey", "ai-neon-city")
            .put("type", "ai_reference")
            .put("packagePath", "ai-reference/neon_city.png")
            .put("storagePath", asset.storagePath)
            .put("width", asset.width)
            .put("height", asset.height)
            .put("sha256", image.sha256())
            .put("description", asset.description)
            .put("prompt", "Legacy prompt.")
        val manifest = JSONObject()
            .put("packId", "old-combined-pack")
            .put("version", 1)
            .put("resources", JSONArray().put(resource))
        return zipArchive(mapOf("manifest.json" to manifest.toString().toByteArray(), "ai-reference/neon_city.png" to image))
    }

    private fun zipArchive(entries: Map<String, ByteArray>): ByteArray =
        ByteArrayOutputStream().use { output ->
            ZipOutputStream(output).use { zip ->
                entries.forEach { (name, bytes) ->
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(bytes)
                    zip.closeEntry()
                }
            }
            output.toByteArray()
        }

    private fun ByteArray.sha256(): String =
        MessageDigest.getInstance("SHA-256").digest(this).joinToString("") {
            (it.toInt() and 0xFF).toString(16).padStart(2, '0')
        }

    private fun promptPath(assetId: Long) = "assets/camera-pack-prompts/$assetId.md"

    private fun aiCamera() = CameraProfile(
        id = 6,
        key = "ai-neon-city",
        isUserCreated = false,
        kind = CameraKind.AI,
        name = "AI Summer",
        description = null,
        prompt = null,
        configJson = "{}",
        sortOrder = 50,
        isEnabled = false,
        isUnlocked = false,
    )

    private fun isolatedContext(base: Context): Context {
        val root = File(base.cacheDir, "camera-resource-pack-${UUID.randomUUID()}").apply { mkdirs() }
        return object : ContextWrapper(base) {
            override fun getFilesDir(): File = File(root, "files").apply { mkdirs() }
        }
    }

    private val resourceMetadata = mapOf(
        "sticker-summer-sky" to CameraAsset(1001, 9, null, AssetKind.BACKGROUND, "assets/sticker_background_summer_sky.jpg", 2160, 4680, "Summer sky background", "resource_pack", 0),
        "sticker-sakura-city" to CameraAsset(1002, 10, null, AssetKind.BACKGROUND, "assets/sticker_background_sakura_city.jpg", 2160, 4320, "Sakura city background", "resource_pack", 0),
        "sticker-tropical-island" to CameraAsset(1003, 11, null, AssetKind.BACKGROUND, "assets/sticker_background_tropical_island.jpg", 2160, 3845, "Tropical island background", "resource_pack", 0),
        "ai-neon-city" to CameraAsset(1004, 6, null, AssetKind.AI_REFERENCE, "assets/ai_reference_neon_city.png", 1664, 2496, "AI reference: neon comic city composition and pose", "resource_pack", 0),
        "ai-voxel-buddy" to CameraAsset(1006, 8, null, AssetKind.AI_REFERENCE, "assets/ai_reference_voxel_world.png", 1664, 2496, "AI reference: blocky voxel-world selfie composition", "resource_pack", 0),
        "ai-wanted-poster" to CameraAsset(1010, 15, null, AssetKind.AI_REFERENCE, "assets/ai_reference_wanted_poster.png", 1024, 1536, "AI template: Wild West donut-thief wanted poster", "resource_pack", 0),
    )
}
