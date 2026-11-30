package com.luma.core.creation.prompt

import java.io.File

/**
 * Reads prompt templates directly from this module's `src/main/assets/prompts` directory so
 * prompt tests run as plain JVM tests without Robolectric. Gradle runs unit tests with the module
 * directory as the working directory, so the relative path below resolves without extra setup.
 */
class FilePromptSource(private val root: File = File("src/main/assets/prompts")) : PromptSource {
    override fun read(path: String): String = File(root, path).readText()

    override fun list(dir: String): List<String> {
        val target = if (dir.isEmpty()) root else File(root, dir)
        return target.list()?.sorted().orEmpty()
    }
}
