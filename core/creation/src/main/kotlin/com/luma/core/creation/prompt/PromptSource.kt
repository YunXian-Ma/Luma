package com.luma.core.creation.prompt

/** 从 `prompts/` 目录读取提示词模板的数据源接口；所有路径均相对于该目录。 */
interface PromptSource {
    /** 返回 [path] 处的原始模板文本，例如 `"camera_architect/system.v1.md"`。 */
    fun read(path: String): String

    /** 列出 [dir] 下的直接子文件名（不递归），例如 `"camera_architect/tools"`。 */
    fun list(dir: String): List<String>
}
