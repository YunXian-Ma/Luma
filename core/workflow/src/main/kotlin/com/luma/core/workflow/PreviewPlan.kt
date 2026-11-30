package com.luma.core.workflow

import com.luma.core.model.camera.CameraProfile
import com.luma.core.model.camera.EffectConfig

/** A canvas-placed decoration, cheap enough to draw as a Compose overlay during framing. */
data class PreviewOverlay(
    val assetId: Long,
    val fit: AssetFit,
    val mode: BlendMode,
    val anchorX: Float,
    val anchorY: Float,
    val scale: Float,
    val rotationDeg: Float,
    val opacity: Float,
)

/** What the viewfinder can show cheaply: the color grade and any canvas-placed asset overlays. */
data class PreviewPlan(val grade: EffectConfig, val overlays: List<PreviewOverlay>)

/**
 * Framing only renders the parts that don't need subject segmentation: the first [GradeNode]'s
 * color matrix, and [BlendNode]s that place an [AssetNode] relative to the canvas.
 */
fun CameraWorkflow.previewPlan(): PreviewPlan {
    val nodeById = nodes.associateBy { it.id }
    val grade = nodes.filterIsInstance<GradeNode>().firstOrNull()?.effect ?: EffectConfig.Identity
    val overlays = nodes.filterIsInstance<BlendNode>()
        .filter { it.placement == Placement.CANVAS }
        .mapNotNull { blend ->
            val top = nodeById[blend.inputs.getOrNull(1)] as? AssetNode ?: return@mapNotNull null
            PreviewOverlay(
                assetId = top.assetId,
                fit = top.fit,
                mode = blend.mode,
                anchorX = blend.anchorX,
                anchorY = blend.anchorY,
                scale = blend.scale,
                rotationDeg = blend.rotationDeg,
                opacity = blend.opacity,
            )
        }
    return PreviewPlan(grade, overlays)
}

/** Parses [CameraProfile.configJson] and builds its preview plan; null if it isn't a workflow camera. */
fun CameraProfile.previewPlan(): PreviewPlan? = parseWorkflow(configJson)?.previewPlan()
