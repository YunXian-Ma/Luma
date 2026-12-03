package com.luma.core.workflow

import com.luma.core.model.camera.EffectConfig
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Pseudo node id referring to the original captured photo. */
const val PHOTO = "photo"

enum class AssetFit { COVER, CONTAIN, STRETCH }

enum class BlendMode { NORMAL, SCREEN, ADD, MULTIPLY }

enum class Placement { CANVAS, SUBJECT }

/** AI_CREATIVE swaps the face into a resource-pack template remotely; LOCAL_STICKER runs the node graph on device. */
enum class CameraWorkflowMode { AI_CREATIVE, LOCAL_STICKER }

/** An ordered list of nodes saved in camera_profile.config_json; the output node is the final frame. */
@Serializable
data class CameraWorkflow(
    val version: Int = 1,
    val nodes: List<WorkflowNode>,
    val output: String,
    val mode: CameraWorkflowMode = CameraWorkflowMode.LOCAL_STICKER,
    val generationPrompt: String? = null,
    val referenceImageAssetId: Long? = null,
    /** AI_CREATIVE only: the model draws a rows×columns sheet of frames that is sliced into a looping GIF. */
    val sprite: SpriteSheet? = null,
)

/** Layout of a generated animation sheet; frames are read left to right, top to bottom. */
@Serializable
data class SpriteSheet(
    val rows: Int,
    val columns: Int,
    /** Display time of each frame. */
    val frameMs: Int = 140,
) {
    val frameCount: Int get() = rows * columns
}

@Serializable
sealed interface WorkflowNode {
    val id: String
    val inputs: List<String>
}

/** Segments the person out of [PHOTO], producing a layer with a transparent background. */
@Serializable
@SerialName("subject")
data class SubjectNode(
    override val id: String,
    override val inputs: List<String> = listOf(PHOTO),
) : WorkflowNode

/** Places a generated/picked asset; has no inputs since it originates a layer. */
@Serializable
@SerialName("asset")
data class AssetNode(
    override val id: String,
    val assetId: Long,
    val fit: AssetFit = AssetFit.COVER,
    override val inputs: List<String> = emptyList(),
) : WorkflowNode

/** Spreads a glow outward from the subject's silhouette. */
@Serializable
@SerialName("glow")
data class GlowNode(
    override val id: String,
    override val inputs: List<String>,
    /** 0xRRGGBB. */
    val color: Int,
    /** 0.005..0.15, fraction of the short edge. */
    val radius: Float,
    /** 0..1 */
    val strength: Float,
) : WorkflowNode

/** Composites the second input (top) onto the first (base). */
@Serializable
@SerialName("blend")
data class BlendNode(
    override val id: String,
    override val inputs: List<String>,
    val mode: BlendMode = BlendMode.NORMAL,
    /** 0..1 */
    val opacity: Float = 1f,
    /** Whether the anchor is relative to the canvas or the subject's bounding box. */
    val placement: Placement = Placement.CANVAS,
    /** 0..1 */
    val anchorX: Float = 0.5f,
    /** 0..1 */
    val anchorY: Float = 0.5f,
    /** 0.05..4 */
    val scale: Float = 1f,
    /** -180..180 */
    val rotationDeg: Float = 0f,
    /**
     * NORMAL blends of a subject cutout over a background get natural edges: feathered and decontaminated
     * matte, colour match, light wrap and a soft ground shadow.
     */
    val harmonize: Boolean = true,
) : WorkflowNode

/** Applies color grading, sharing its parameters with the existing [EffectConfig]. */
@Serializable
@SerialName("grade")
data class GradeNode(
    override val id: String,
    override val inputs: List<String>,
    val effect: EffectConfig,
) : WorkflowNode
