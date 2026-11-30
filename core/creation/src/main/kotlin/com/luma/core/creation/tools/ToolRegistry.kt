package com.luma.core.creation.tools

import kotlinx.serialization.json.JsonObject

data class ToolDefinition(val name: String, val description: String, val parametersSchema: JsonObject)

class ToolRegistry(tools: List<Tool>) {
    private val byName = tools.associateBy { it.name }

    fun definitions(): List<ToolDefinition> = byName.values.map { ToolDefinition(it.name, it.description, it.parametersSchema) }

    fun find(name: String): Tool? = byName[name]
}
