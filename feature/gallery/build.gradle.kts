import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.io.BufferedOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

plugins {
    id("luma.android.feature")
}

android {
    namespace = "com.luma.feature.gallery"

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

abstract class PackageCameraResourcePacksTask : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sourceDirectory: DirectoryProperty

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun packagePacks() {
        val source = sourceDirectory.get().asFile
        val archiveDirectory = outputDirectory.get().dir("camera-packs").asFile
        val coverDirectory = outputDirectory.get().dir("camera-covers").asFile
        listOf(archiveDirectory, coverDirectory).forEach { directory ->
            check(directory.exists() || directory.mkdirs())
            directory.listFiles().orEmpty().filter { it.isFile }.forEach { check(it.delete()) }
        }

        val cameraDirectories = source.listFiles().orEmpty()
            .filter { it.isDirectory }
            .sortedBy(File::getName)
        check(cameraDirectories.isNotEmpty())

        cameraDirectories.forEach { cameraDirectory ->
            // cover.jpg is published beside the packs so the catalog can show it before the pack is downloaded.
            val cover = File(cameraDirectory, "cover.jpg")
            if (cover.isFile) cover.copyTo(File(coverDirectory, "${cameraDirectory.name}.jpg"))
            val files = cameraDirectory.listFiles().orEmpty().filter { it.name != "cover.jpg" }.sortedBy(File::getName)
            // Capture modes built into the app (native, cutout, ...) only ship a cover, no downloadable pack.
            if (files.isEmpty()) {
                check(cover.isFile) { "${cameraDirectory.name} has neither a pack nor a cover" }
                return@forEach
            }
            check(files.all(File::isFile))
            check(files.none { it.name == "manifest.json" })
            ZipOutputStream(BufferedOutputStream(File(archiveDirectory, "${cameraDirectory.name}.zip").outputStream())).use { zip ->
                files.forEach { file ->
                    zip.putNextEntry(ZipEntry(file.name))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
    }
}

val packageCameraResourcePacks = tasks.register<PackageCameraResourcePacksTask>("packageCameraResourcePacks") {
    sourceDirectory.set(layout.projectDirectory.dir("resource-packs"))
    outputDirectory.set(layout.buildDirectory.dir("generated/perCameraResourcePackAssets"))
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(
            packageCameraResourcePacks,
            PackageCameraResourcePacksTask::outputDirectory,
        )
    }
}

dependencies {
    testImplementation(project(":core:image"))
    testImplementation(libs.robolectric)
}
