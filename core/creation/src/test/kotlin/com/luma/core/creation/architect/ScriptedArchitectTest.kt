package com.luma.core.creation.architect

import com.luma.core.common.LumaError
import com.luma.core.creation.prompt.FilePromptSource
import com.luma.core.creation.tools.ToolContext
import com.luma.core.workflow.AssetNode
import com.luma.core.workflow.WorkflowValidator
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ScriptedArchitectTest {
    private lateinit var book: RecipeBook
    private lateinit var fallback: Recipe
    private val context = ToolContext("draft-1")

    @Before
    fun setUp() {
        book = RecipeBook.load(FilePromptSource())
        fallback = book.recipes.first { it.id == "fallback" }
    }

    private fun design(text: String, tool: FakeGenerateAssetTool, answers: List<String> = emptyList()): List<CreationEvent> {
        val architect = ScriptedArchitect(book, fallback)
        val request = CreationRequest(text = text, locale = "zh-CN", answers = answers)
        return runBlocking { architect.design(request, dispatcherWith(tool), context).toList() }
    }

    @Test
    fun chineseSakuraRequestPicksAnimeSakura() {
        val tool = FakeGenerateAssetTool()
        val events = design("我想要一个樱花风格的动漫相机", tool)

        val final = events.filterIsInstance<CreationEvent.Final>().single()
        assertEquals("Anime Sakura", final.design.name)
        assertEquals(2, tool.callCount)
    }

    @Test
    fun cyberAndEnergyKeywordsPickTheirRecipes() {
        val cyberFinal = design("赛博朋克霓虹风格相机", FakeGenerateAssetTool()).filterIsInstance<CreationEvent.Final>().single()
        assertEquals("Cyber Neon", cyberFinal.design.name)

        val energyFinal = design("蓝色能量特效相机", FakeGenerateAssetTool()).filterIsInstance<CreationEvent.Final>().single()
        assertEquals("Energy Blue", energyFinal.design.name)
    }

    @Test
    fun unmatchedLongTextUsesFallback() {
        val final = design("just a plain everyday portrait camera with nothing special", FakeGenerateAssetTool())
            .filterIsInstance<CreationEvent.Final>()
            .single()

        assertEquals(fallback.name, final.design.name)
    }

    @Test
    fun shortTextAsksOneQuestionAndStops() {
        val events = design("hi", FakeGenerateAssetTool())

        assertEquals(1, events.size)
        val question = events.single() as CreationEvent.Question
        assertEquals(CreationText.Key("creation.question.style"), question.text)
        assertEquals(4, question.choices.size)
    }

    @Test
    fun answerAfterQuestionProducesFinal() {
        val events = design("hi", FakeGenerateAssetTool(), answers = listOf("樱花"))

        val final = events.filterIsInstance<CreationEvent.Final>().single()
        assertEquals("Anime Sakura", final.design.name)
    }

    @Test
    fun eventsComeInTheDocumentedOrder() {
        val events = design("赛博朋克霓虹风格相机", FakeGenerateAssetTool())

        assertEquals(
            listOf(
                CreationEvent.Thinking::class,
                CreationEvent.ToolCalled::class,
                CreationEvent.ToolFinished::class,
                CreationEvent.Thinking::class,
                CreationEvent.Final::class,
            ),
            events.map { it::class },
        )
    }

    @Test
    fun finalWorkflowPassesValidatorWithToolReturnedIds() {
        val events = design("樱花动漫风格相机", FakeGenerateAssetTool())
        val final = events.filterIsInstance<CreationEvent.Final>().single()

        val assetIds = final.design.workflow.nodes.filterIsInstance<AssetNode>().map { it.assetId }.toSet()
        assertEquals(setOf(101L, 102L), assetIds)
        assertTrue(WorkflowValidator.validate(final.design.workflow, assetIds).isEmpty())
    }

    @Test
    fun toolFailureEmitsFailedAndNoFinal() {
        val events = design("樱花动漫风格相机", FakeGenerateAssetTool(failOnCall = 1))

        assertTrue(events.none { it is CreationEvent.Final })
        val failed = events.last() as CreationEvent.Failed
        assertEquals(LumaError.ASSET_FAILED, failed.error)
    }

    @Test
    fun whitespaceOnlyTextAsksAQuestion() {
        val events = design("   ", FakeGenerateAssetTool())

        assertTrue(events.single() is CreationEvent.Question)
    }
}
