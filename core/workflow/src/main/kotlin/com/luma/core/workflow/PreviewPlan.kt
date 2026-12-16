package com.luma.core.workflow

import com.luma.core.model.camera.CameraProfile
import com.luma.core.model.camera.EffectConfig

/** 按画布定位的装饰叠加层，开销足够低，可在取景框实时预览时由 Compose 直接绘制。 */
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

/** 取景器可低成本实时展示的预览方案：包含调色矩阵配置与所有按画布定位的素材叠加层。 */
data class PreviewPlan(val grade: EffectConfig, val overlays: List<PreviewOverlay>)

/**
 * 取景阶段仅渲染无需主体分割的部分：首个 [GradeNode] 的色彩矩阵，
 * 以及将 [AssetNode] 相对画布定位的 [BlendNode] 叠加层。
 */
fun CameraWorkflow.previewPlan(): PreviewPlan {
    val nodeById = nodes.associateBy { it.id }
    val grade = nodes.filterIsInstance<GradeNode>().firstOrNull()?.effect ?: EffectConfig.Identity
    // 仅提取基于画布定位且顶层输入为 AssetNode 的混合节点用于预览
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

/** 解析 [CameraProfile.configJson] 并构建预览方案；若非工作流相机则返回 null。 */
fun CameraProfile.previewPlan(): PreviewPlan? = parseWorkflow(configJson)?.previewPlan()
