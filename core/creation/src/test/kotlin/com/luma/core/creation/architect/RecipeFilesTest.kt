package com.luma.core.creation.architect

import com.luma.core.creation.prompt.FilePromptSource
import com.luma.core.workflow.WorkflowLimits
import com.luma.core.workflow.WorkflowValidator
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeFilesTest {
    @Test
    fun everyRecipeFileParsesAndValidatesWithFakeIds() {
        val book = RecipeBook.load(FilePromptSource())
        assertTrue("expected at least one recipe", book.recipes.isNotEmpty())

        book.recipes.forEach { recipe ->
            assertTrue(
                "${recipe.id} has ${recipe.assets.size} assets, over the ${WorkflowLimits.MAX_ASSETS_PER_CAMERA} limit",
                recipe.assets.size <= WorkflowLimits.MAX_ASSETS_PER_CAMERA,
            )

            val fakeIds = (1..recipe.assets.size).map { it.toLong() }
            val workflow = recipe.workflow.remapAssetIds(fakeIds)
            val issues = WorkflowValidator.validate(workflow, fakeIds.toSet())

            assertTrue("${recipe.id} failed validation: $issues", issues.isEmpty())
        }
    }
}
