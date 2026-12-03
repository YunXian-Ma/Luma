package com.luma.core.creation.prompt

// Android's regex engine rejects an unescaped closing brace that the JVM accepts, so both are escaped.
private val PLACEHOLDER = Regex("\\{\\{(\\w+)\\}\\}")

/** Renders `{{name}}` placeholders in prompt templates; ~20 lines as called for in the design doc. */
object PromptTemplate {
    /** Every distinct placeholder name used in [template]. */
    fun placeholders(template: String): Set<String> = PLACEHOLDER.findAll(template).map { it.groupValues[1] }.toSet()

    /**
     * Replaces every `{{name}}` in [template] with `values[name]`, scanning [template] itself
     * exactly once so a value that contains `{{...}}` is never expanded again. Throws
     * [IllegalArgumentException] if any placeholder has no value.
     */
    fun render(template: String, values: Map<String, String>): String = PLACEHOLDER.replace(template) { match ->
        val name = match.groupValues[1]
        values[name] ?: throw IllegalArgumentException("Missing value for prompt placeholder \"$name\"")
    }
}
