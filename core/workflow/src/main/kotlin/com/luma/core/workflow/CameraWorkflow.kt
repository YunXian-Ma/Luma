package com.luma.core.workflow

import com.luma.core.model.camera.EffectConfig
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Pseudo node id referring to the original captured photo. */
const val PHOTO = "photo"

enum class AssetFit { COVER, CONTAIN, STRETCH }

enum class BlendMode { NORMAL, SCREEN, ADD, MULTIPLY }

enum class Placement { CANVAS, SUBJECT }

/** How much of the captured image is sent to the model as the user's visual identity/input. */
enum class AIInputMode {
    /** A face-focused crop, with a transparent person cutout as fallback when no face is found. */
    FACE_CROP,
    /** The full person cut out from its background. */
    PERSON_CUTOUT,
    /** The complete captured image, without segmentation or cropping. */
    FULL_PHOTO,
}

/** AI_CREATIVE sends configured inputs to an image model; LOCAL_STICKER runs the node graph on device. */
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
    /** AI_CREATIVE only: a prompt-only resource pack, used when the camera has no template image. */
    val promptPackKey: String? = null,
    /** Whether to send the optional reference image as a second AI input; null infers from its presence. */
    val includeReferenceImage: Boolean? = null,
    /** Optional segmentation/crop policy; each camera chooses from the workflow data. */
    val aiInputMode: AIInputMode = AIInputMode.FACE_CROP,
    /** Optional grid layout the model should generate. */
    val sprite: SpriteSheet? = null,
    /** Whether to split the generated grid into cells; null defaults to true when a grid exists. */
    val splitSpriteSheet: Boolean? = null,
    /** Whether to encode output as GIF; null defaults to true when a grid exists. */
    val encodeGif: Boolean? = null,
) {
    val shouldIncludeReferenceImage: Boolean get() = includeReferenceImage ?: (referenceImageAssetId != null)
    val shouldSplitSpriteSheet: Boolean get() = splitSpriteSheet ?: (sprite != null)
    val shouldEncodeGif: Boolean get() = encodeGif ?: (sprite != null)
}

/** Layout of a generated animation sheet; frames are read left to right, top to bottom. */
@Serializable
data class SpriteSheet(
    val rows: Int,
    val columns: Int,
    /** Display time of each frame. */
    val frameMs: Int = 140,
    /** Optional per-frame width in pixels; when set with [frameHeight], enforces exact frame proportions. */
    val frameWidth: Int? = null,
    /** Optional per-frame height in pixels; when set with [frameWidth], enforces exact frame proportions. */
    val frameHeight: Int? = null,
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
