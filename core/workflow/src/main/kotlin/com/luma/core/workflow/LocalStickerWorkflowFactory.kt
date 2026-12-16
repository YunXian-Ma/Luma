package com.luma.core.workflow

/** 构建固定的本地贴纸流水线：先铺背景，再叠加拍摄人像，最后依次叠加透明前景贴纸。 */
object LocalStickerWorkflowFactory {
    /**
     * 根据背景素材 ID 与前景叠加素材 ID 列表生成本地贴纸 [CameraWorkflow]。
     */
    fun create(backgroundAssetId: Long, overlayAssetIds: List<Long>): CameraWorkflow {
        val background = AssetNode(id = "background", assetId = backgroundAssetId)
        val person = SubjectNode(id = "person")
        // 初始节点图：背景 -> 人像抠图 -> 将人像合成到背景之上
        val nodes = mutableListOf<WorkflowNode>(
            background,
            person,
            BlendNode(
                id = "person_over_background",
                inputs = listOf(background.id, person.id),
            ),
        )
        var currentOutput = "person_over_background"

        // 按顺序把每个透明前景素材叠加到当前输出之上
        overlayAssetIds.forEachIndexed { index, assetId ->
            val overlay = AssetNode(id = "overlay_$index", assetId = assetId)
            val blend = BlendNode(
                id = "overlay_blend_$index",
                inputs = listOf(currentOutput, overlay.id),
            )
            nodes += overlay
            nodes += blend
            currentOutput = blend.id
        }

        return CameraWorkflow(
            nodes = nodes,
            output = currentOutput,
            mode = CameraWorkflowMode.LOCAL_STICKER,
        )
    }
}
