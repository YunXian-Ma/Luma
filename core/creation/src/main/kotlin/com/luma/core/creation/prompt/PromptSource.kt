package com.luma.core.creation.prompt

/** Reads prompt templates from `prompts/`; all paths are relative to that directory. */
interface PromptSource {
    /** Returns the raw template text at [path], e.g. `"camera_architect/system.v1.md"`. */
    fun read(path: String): String

    /** Lists the direct child file names of [dir] (no recursion), e.g. `"camera_architect/tools"`. */
    fun list(dir: String): List<String>
}
