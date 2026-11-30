package com.luma.core.creation.architect

import com.luma.core.creation.prompt.PromptSource
import com.luma.core.workflow.WorkflowJson

private const val RECIPES_DIR = "recipes"

/** The recipes [ScriptedArchitect] can pick from, loaded from the `*.json` files under `prompts/recipes/`. */
class RecipeBook(val recipes: List<Recipe>) {
    /**
     * The recipe with the most (case-insensitive) keyword hits in [text]; null if none match. A
     * recipe with no keywords (like `fallback`) can never win a match.
     */
    fun match(text: String): Recipe? = recipes
        .map { recipe -> recipe to recipe.keywords.count { keyword -> text.contains(keyword, ignoreCase = true) } }
        .filter { (_, hits) -> hits > 0 }
        .maxByOrNull { (_, hits) -> hits }
        ?.first

    companion object {
        /** Loads every `*.json` recipe file under `prompts/recipes/`. */
        fun load(source: PromptSource): RecipeBook {
            val recipes = source.list(RECIPES_DIR)
                .filter { it.endsWith(".json") }
                .map { fileName -> WorkflowJson.decodeFromString(Recipe.serializer(), source.read("$RECIPES_DIR/$fileName")) }
            return RecipeBook(recipes)
        }
    }
}
