package com.luma.core.creation.architect

import com.luma.core.creation.tools.AssetSpec
import com.luma.core.creation.tools.ToolContext
import com.luma.core.creation.tools.ToolDispatcher
import com.luma.core.creation.tools.ToolResult
import com.luma.core.workflow.WorkflowValidator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

private const val MIN_REQUEST_LENGTH = 4
private const val TOOL_NAME = "generate_asset"

/**
 * A scripted stand-in for a real model, used until a live architect is wired up. It picks a
 * [Recipe] from [book] by keyword (or [fallback] if none match), asks one clarifying question for
 * requests that are too short to say anything about, and otherwise replays the matched recipe's
 * asset calls and workflow verbatim.
 */
class ScriptedArchitect(private val book: RecipeBook, private val fallback: Recipe) : CameraArchitect {
    override fun design(request: CreationRequest, dispatcher: ToolDispatcher, context: ToolContext): Flow<CreationEvent> = flow {
        val merged = (listOf(request.text) + request.answers).joinToString(" ")
        val isTooShort = merged.count { !it.isWhitespace() } < MIN_REQUEST_LENGTH
        if (request.answers.isEmpty() && isTooShort) {
            emit(CreationEvent.Question(CreationText.Key("creation.question.style"), styleChoices()))
            return@flow
        }

        emit(CreationEvent.Thinking(CreationText.Key("creation.thinking.understand")))
        val recipe = book.match(merged) ?: fallback

        val assetIds = mutableListOf<Long>()
        for ((index, spec) in recipe.assets.withIndex()) {
            val callId = "${recipe.id}-asset-$index"
            val argsJson = Json.encodeToString(AssetSpec.serializer(), spec)
            emit(CreationEvent.ToolCalled(callId, TOOL_NAME, argsJson))
            val result = dispatcher.dispatch(TOOL_NAME, argsJson, context)
            emit(CreationEvent.ToolFinished(callId, TOOL_NAME, result))
            when (result) {
                is ToolResult.Ok -> assetIds += result.json.getValue("assetId").jsonPrimitive.long
                is ToolResult.Failed -> {
                    emit(CreationEvent.Failed(result.error))
                    return@flow
                }
            }
        }

        emit(CreationEvent.Thinking(CreationText.Key("creation.thinking.compose")))
        val workflow = recipe.workflow.remapAssetIds(assetIds)
        WorkflowValidator.requireValid(workflow, assetIds.toSet())
        emit(CreationEvent.Final(CameraDesign(recipe.name, recipe.description, workflow)))
    }

    /** The four non-fallback recipes, offered as the clarifying question's choices. */
    private fun styleChoices(): List<CreationText> =
        book.recipes.filter { it.id != fallback.id }.map { CreationText.Key("creation.style.${it.id}") }
}
