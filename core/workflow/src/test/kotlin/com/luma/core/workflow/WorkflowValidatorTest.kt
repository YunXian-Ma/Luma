package com.luma.core.workflow

import com.luma.core.common.LumaError
import com.luma.core.common.LumaException
import com.luma.core.model.camera.EffectConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** subject -> background asset -> blend(person over bg) -> petals asset -> blend(screen, subject-placed) -> grade. */
private fun sakuraPortrait(): CameraWorkflow {
    val subject = SubjectNode(id = "subject")
    val background = AssetNode(id = "bg", assetId = 1L)
    val personOverBg = BlendNode(id = "person_over_bg", inputs = listOf("bg", "subject"))
    val petals = AssetNode(id = "petals", assetId = 2L)
    val petalsOverlay = BlendNode(
        id = "petals_overlay",
        inputs = listOf("person_over_bg", "petals"),
        mode = BlendMode.SCREEN,
        placement = Placement.SUBJECT,
    )
    val grade = GradeNode(id = "grade", inputs = listOf("petals_overlay"), effect = EffectConfig.forPreset("vintage-film"))
    return CameraWorkflow(nodes = listOf(subject, background, personOverBg, petals, petalsOverlay, grade), output = "grade")
}

private val sakuraAssetIds = setOf(1L, 2L)

class WorkflowValidatorTest {
    @Test
    fun validWorkflowHasNoIssues() {
        assertTrue(WorkflowValidator.validate(sakuraPortrait(), sakuraAssetIds).isEmpty())
    }

    @Test
    fun duplicateIdIsRejected() {
        val workflow = sakuraPortrait()
        val duplicated = workflow.copy(nodes = workflow.nodes + AssetNode(id = "bg", assetId = 1L))

        val issues = WorkflowValidator.validate(duplicated, sakuraAssetIds)

        assertEquals(listOf(WorkflowIssue(WorkflowIssueCode.DUPLICATE_ID, "bg")), issues)
    }

    @Test
    fun forwardReferenceIsRejected() {
        val workflow = CameraWorkflow(
            nodes = listOf(
                SubjectNode(id = "subject"),
                BlendNode(id = "blend", inputs = listOf("subject", "future")),
                AssetNode(id = "future", assetId = 1L),
            ),
            output = "blend",
        )

        val issues = WorkflowValidator.validate(workflow, setOf(1L))

        assertEquals(listOf(WorkflowIssue(WorkflowIssueCode.UNKNOWN_INPUT, "blend")), issues)
    }

    @Test
    fun unknownAssetIsRejected() {
        val issues = WorkflowValidator.validate(sakuraPortrait(), setOf(1L))

        assertEquals(listOf(WorkflowIssue(WorkflowIssueCode.UNKNOWN_ASSET, "petals")), issues)
    }

    @Test
    fun missingOutputIsRejected() {
        val workflow = sakuraPortrait().copy(output = "nonexistent")

        val issues = WorkflowValidator.validate(workflow, sakuraAssetIds)

        assertEquals(listOf(WorkflowIssue(WorkflowIssueCode.MISSING_OUTPUT, null)), issues)
    }

    @Test
    fun thirteenNodesAreRejected() {
        val nodes = (1..13).map { SubjectNode(id = "s$it") }
        val workflow = CameraWorkflow(nodes = nodes, output = "s1")

        val issues = WorkflowValidator.validate(workflow, emptySet())

        assertEquals(listOf(WorkflowIssue(WorkflowIssueCode.TOO_MANY_NODES, null)), issues)
    }

    @Test
    fun nineAssetNodesAreRejected() {
        val nodes = (1..9).map { AssetNode(id = "a$it", assetId = it.toLong()) }
        val workflow = CameraWorkflow(nodes = nodes, output = "a1")

        val issues = WorkflowValidator.validate(workflow, (1..9).map(Int::toLong).toSet())

        assertEquals(listOf(WorkflowIssue(WorkflowIssueCode.TOO_MANY_ASSETS, null)), issues)
    }

    @Test
    fun nanOpacityAndNegativeRadiusAreRejected() {
        val workflow = CameraWorkflow(
            nodes = listOf(
                SubjectNode(id = "subject"),
                GlowNode(id = "glow", inputs = listOf("subject"), color = 0xFFFFFF, radius = -0.01f, strength = 0.5f),
                BlendNode(id = "blend", inputs = listOf("subject", "glow"), opacity = Float.NaN),
            ),
            output = "blend",
        )

        val issues = WorkflowValidator.validate(workflow, emptySet())

        assertEquals(
            setOf(
                WorkflowIssue(WorkflowIssueCode.PARAM_OUT_OF_RANGE, "glow"),
                WorkflowIssue(WorkflowIssueCode.PARAM_OUT_OF_RANGE, "blend"),
            ),
            issues.toSet(),
        )
        assertEquals(2, issues.size)
    }

    @Test
    fun subjectMustTakePhoto() {
        val workflow = CameraWorkflow(
            nodes = listOf(AssetNode(id = "bg", assetId = 1L), SubjectNode(id = "subject", inputs = listOf("bg"))),
            output = "subject",
        )

        val issues = WorkflowValidator.validate(workflow, setOf(1L))

        assertEquals(listOf(WorkflowIssue(WorkflowIssueCode.WRONG_INPUT_TYPE, "subject")), issues)
    }

    @Test
    fun glowMustTakeASubject() {
        val workflow = CameraWorkflow(
            nodes = listOf(
                AssetNode(id = "bg", assetId = 1L),
                GlowNode(id = "glow", inputs = listOf("bg"), color = 0xFFFFFF, radius = 0.05f, strength = 0.5f),
            ),
            output = "glow",
        )

        val issues = WorkflowValidator.validate(workflow, setOf(1L))

        assertEquals(listOf(WorkflowIssue(WorkflowIssueCode.WRONG_INPUT_TYPE, "glow")), issues)
    }

    @Test
    fun blendNeedsTwoInputs() {
        val workflow = CameraWorkflow(
            nodes = listOf(SubjectNode(id = "subject"), BlendNode(id = "blend", inputs = listOf("subject"))),
            output = "blend",
        )

        val issues = WorkflowValidator.validate(workflow, emptySet())

        assertEquals(listOf(WorkflowIssue(WorkflowIssueCode.WRONG_INPUT_COUNT, "blend")), issues)
    }

    @Test
    fun requireValidThrowsWorkflowInvalid() {
        val workflow = sakuraPortrait().copy(output = "nonexistent")

        val exception = assertThrows(LumaException::class.java) {
            WorkflowValidator.requireValid(workflow, sakuraAssetIds)
        }

        assertEquals(LumaError.WORKFLOW_INVALID, exception.error)
    }

    @Test
    fun aiCreativeAllowsKnownReferenceImageWithoutEmbeddedPrompt() {
        val workflow = CameraWorkflow(
            nodes = emptyList(),
            output = "",
            mode = CameraWorkflowMode.AI_CREATIVE,
            referenceImageAssetId = 1004L,
        )

        assertTrue(WorkflowValidator.validate(workflow, setOf(1004L)).isEmpty())
    }

    @Test
    fun aiCreativeRequiresAReferenceOnlyWhenCompositionIsEnabled() {
        val workflow = CameraWorkflow(
            nodes = emptyList(),
            output = "",
            mode = CameraWorkflowMode.AI_CREATIVE,
            includeReferenceImage = true,
        )

        assertEquals(
            listOf("MISSING_REFERENCE_IMAGE"),
            WorkflowValidator.validate(workflow, emptySet()).map { it.code.name },
        )
    }

    @Test
    fun aiCreativeAllowsReferencePromptAndSpriteToBeOmitted() {
        val workflow = CameraWorkflow(
            nodes = emptyList(),
            output = "",
            mode = CameraWorkflowMode.AI_CREATIVE,
            includeReferenceImage = false,
        )

        assertTrue(WorkflowValidator.validate(workflow, emptySet()).isEmpty())
    }

    @Test
    fun aiCreativeRequiresGridLayoutWhenSplittingIsEnabled() {
        val workflow = CameraWorkflow(
            nodes = emptyList(),
            output = "",
            mode = CameraWorkflowMode.AI_CREATIVE,
            includeReferenceImage = false,
            splitSpriteSheet = true,
        )

        assertEquals(
            listOf("INVALID_OUTPUT_CONFIGURATION"),
            WorkflowValidator.validate(workflow, emptySet()).map { it.code.name },
        )
    }

    @Test
    fun aiCreativeAllowsThirtyFrameSixByFiveSpriteSheet() {
        val workflow = CameraWorkflow(
            nodes = emptyList(),
            output = "",
            mode = CameraWorkflowMode.AI_CREATIVE,
            promptPackKey = "ai-meme-calm-loop-30",
            includeReferenceImage = false,
            sprite = SpriteSheet(rows = 6, columns = 5, frameMs = 100, frameWidth = 240, frameHeight = 300),
            splitSpriteSheet = true,
            encodeGif = true,
        )

        assertTrue(WorkflowValidator.validate(workflow, emptySet()).isEmpty())
    }

    @Test
    fun aiCreativeRejectsAnUnknownReferenceImage() {
        val workflow = CameraWorkflow(
            nodes = emptyList(),
            output = "",
            mode = CameraWorkflowMode.AI_CREATIVE,
            referenceImageAssetId = 1004L,
        )

        assertEquals(
            listOf("UNKNOWN_REFERENCE_IMAGE"),
            WorkflowValidator.validate(workflow, emptySet()).map { it.code.name },
        )
    }

    @Test
    fun aiCreativeRejectsWorkflowNodesThatWouldBeIgnoredByDirectRendering() {
        val workflow = CameraWorkflow(
            nodes = listOf(SubjectNode(id = "subject")),
            output = "subject",
            mode = CameraWorkflowMode.AI_CREATIVE,
            referenceImageAssetId = 1004L,
        )

        val issues = WorkflowValidator.validate(workflow, setOf(1004L))

        assertEquals(listOf("AI_CREATIVE_HAS_WORKFLOW_NODES"), issues.map { it.code.name })
    }
}
