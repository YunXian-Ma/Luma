package com.luma.core.creation.prompt

// Android 的正则引擎会拒绝 JVM 允许的未转义右花括号，因此左右花括号均需转义。
private val PLACEHOLDER = Regex("\\{\\{(\\w+)\\}\\}")

/** 渲染提示词模板中的 `{{name}}` 占位符；按设计文档约定保持精简实现。 */
object PromptTemplate {
    /** 提取 [template] 中使用的所有去重后的占位符名称。 */
    fun placeholders(template: String): Set<String> = PLACEHOLDER.findAll(template).map { it.groupValues[1] }.toSet()

    /**
     * 将 [template] 中的每个 `{{name}}` 替换为 `values[name]`。
     * 仅对 [template] 扫描一次，因此替换值中即使包含 `{{...}}` 也不会被二次展开。
     * 若缺少任意占位符对应的值，则抛出 [IllegalArgumentException]。
     */
    fun render(template: String, values: Map<String, String>): String = PLACEHOLDER.replace(template) { match ->
        val name = match.groupValues[1]
        values[name] ?: throw IllegalArgumentException("Missing value for prompt placeholder \"$name\"")
    }
}
