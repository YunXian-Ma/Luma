package com.luma.core.workflow

import com.luma.core.model.camera.EffectConfig
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun sampleWorkflow(): CameraWorkflow {
    val subject = SubjectNode(id = "subject")
    val background = AssetNode(id = "bg", assetId = 1L, fit = AssetFit.CONTAIN)
    val glow = GlowNode(id = "glow", inputs = listOf("subject"), color = 0xFFCC88, radius = 0.05f, strength = 0.6f)
    val blend = BlendNode(id = "blend", inputs = listOf("bg", "glow"), mode = BlendMode.ADD, placement = Placement.SUBJECT)
    val grade = GradeNode(id = "grade", inputs = listOf("blend"), effect = EffectConfig.forPreset("vintage-film"))
    return CameraWorkflow(nodes = listOf(subject, background, glow, blend, grade), output = "grade")
}

class WorkflowConfigTest {
    @Test
    fun roundTripKeepsEveryNode() {
        val workflow = sampleWorkflow()

        val parsed = parseWorkflow(workflow.toConfigJson())

        assertEquals(workflow, parsed)
    }

    @Test
    fun parseReturnsNullForPlainEffectConfig() {
        assertNull(parseWorkflow("""{"preset":"vintage-film"}"""))
    }

    @Test
    fun parseReturnsNullForUnknownNodeType() {
        val json = """{"workflow":{"version":1,"nodes":[{"type":"mystery","id":"x","inputs":[]}],"output":"x"}}"""

        assertNull(parseWorkflow(json))
    }

    @Test
    fun parseReturnsNullForUnknownKey() {
        val json = """{"workflow":{"version":1,"nodes":[{"type":"asset","id":"bg","assetId":1,"bogus":true}],"output":"bg"}}"""

        assertNull(parseWorkflow(json))
    }

    @Test
    fun toConfigJsonWrapsUnderWorkflowKey() {
        val json = sampleWorkflow().toConfigJson()

        val root = Json.parseToJsonElement(json).jsonObject

        assertEquals(setOf("workflow"), root.keys)
    }

    @Test
    fun absentModeDecodesAndEncodesAsLegacyAiWorkflow() {
        val oldJson = """{"workflow":{"version":1,"nodes":[{"type":"subject","id":"subject","inputs":["photo"]}],"output":"subject"}}"""

        val parsed = parseWorkflow(oldJson)
        assertNotNull(parsed)
        val encoded = Json.parseToJsonElement(parsed!!.toConfigJson()).jsonObject.getValue("workflow").jsonObject

        assertTrue(encoded.containsKey("mode"))
        assertEquals("LEGACY_AI_WORKFLOW", encoded.getValue("mode").jsonPrimitive.content)
    }

    @Test
    fun explicitLocalStickerModeRoundTrips() {
        val json = """{"workflow":{"version":1,"mode":"LOCAL_STICKER","nodes":[{"type":"subject","id":"subject","inputs":["photo"]}],"output":"subject"}}"""

        val parsed = parseWorkflow(json)

        assertNotNull(parsed)
        val encoded = Json.parseToJsonElement(parsed!!.toConfigJson()).jsonObject.getValue("workflow").jsonObject
        assertEquals("LOCAL_STICKER", encoded.getValue("mode").jsonPrimitive.content)
    }

    @Test
    fun aiCreativeReferenceResourceRoundTripsWithoutEmbeddingItsPrompt() {
        val json = """{"workflow":{"version":1,"mode":"AI_CREATIVE","referenceImageAssetId":1004,"nodes":[],"output":""}}"""

        val parsed = parseWorkflow(json)

        assertNotNull(parsed)
        val encoded = Json.parseToJsonElement(parsed!!.toConfigJson()).jsonObject.getValue("workflow").jsonObject
        assertEquals("AI_CREATIVE", encoded.getValue("mode").jsonPrimitive.content)
        assertEquals(1004, encoded.getValue("referenceImageAssetId").jsonPrimitive.content.toLong())
    }
}
