import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction

plugins {
    id("luma.android.library")
}

android {
    namespace = "com.luma.core.database"
}

// docs/database/schema.sql is the single source of truth; it is packaged as an asset at build time.
abstract class CopySchemaTask : DefaultTask() {
    @get:InputFile
    abstract val schema: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copy() {
        schema.get().asFile.copyTo(outputDir.get().file("schema.sql").asFile, overwrite = true)
    }
}

val copySchema = tasks.register<CopySchemaTask>("copySchemaAsset") {
    schema.set(rootProject.layout.projectDirectory.file("docs/database/schema.sql"))
    outputDir.set(layout.buildDirectory.dir("generated/schemaAssets"))
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(copySchema, CopySchemaTask::outputDir)
    }
}

dependencies {
    api(project(":core:model"))
    implementation(project(":core:common"))
    api(libs.androidx.sqlite)
    implementation(libs.androidx.sqlite.bundled)
}
