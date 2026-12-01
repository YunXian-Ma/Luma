package com.luma.app

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import com.luma.core.image.BitmapLoader
import com.luma.core.storage.LumaFileStore
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class BundledCameraAssetInstallerTest {
    @Test
    fun installsMissingAssetsLeavesValidCopiesAndRepairsCorruptFiles() {
        val context = isolatedContext()
        val store = LumaFileStore(context)
        val installer = BundledCameraAssetInstaller(context, store)
        val assets = listOf(
            InstalledAsset("assets/sticker_background_summer_sky.jpg", 2160, 4680),
            InstalledAsset("assets/sticker_background_sakura_city.jpg", 2160, 4320),
            InstalledAsset("assets/sticker_background_tropical_island.jpg", 2160, 3845),
        )

        installer.install()
        val installed = assets.map { asset ->
            val file = store.resolve(asset.path)
            assertTrue("Expected ${asset.path} to be installed", file.isFile)
            assertEquals(asset.width to asset.height, BitmapLoader.bounds(file))
            file to sha256(file)
        }

        installer.install()
        installed.forEach { (file, checksum) -> assertArrayEquals(checksum, sha256(file)) }

        val corrupt = store.resolve(assets.first().path)
        corrupt.writeBytes(byteArrayOf(1, 2, 3, 4))

        installer.install()

        assertEquals(assets.first().width to assets.first().height, BitmapLoader.bounds(corrupt))
    }

    @Test
    fun repairsTruncatedAssetEvenWhenItsHeaderDimensionsAreValid() {
        val context = isolatedContext()
        val store = LumaFileStore(context)
        val installer = BundledCameraAssetInstaller(context, store)
        val path = "assets/sticker_background_summer_sky.jpg"

        installer.install()
        val installed = store.resolve(path)
        val bundledBytes = installed.readBytes()
        installed.writeBytes(bundledBytes.copyOf(bundledBytes.size / 2))
        assertEquals(2160 to 4680, BitmapLoader.bounds(installed))

        installer.install()

        assertArrayEquals(bundledBytes, installed.readBytes())
    }

    private fun isolatedContext(): Context {
        val base = RuntimeEnvironment.getApplication()
        val root = File(base.cacheDir, "bundled-camera-assets-${UUID.randomUUID()}").apply { mkdirs() }
        return object : ContextWrapper(base) {
            override fun getFilesDir(): File = File(root, "files").apply { mkdirs() }
        }
    }

    private fun sha256(file: File): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(file.readBytes())

    private data class InstalledAsset(val path: String, val width: Int, val height: Int)
}
