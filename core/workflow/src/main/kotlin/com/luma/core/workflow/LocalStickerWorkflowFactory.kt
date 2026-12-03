package com.luma.core.workflow

/** Builds the fixed local sticker pipeline: background, captured person, then transparent overlays. */
object LocalStickerWorkflowFactory {
    fun create(backgroundAssetId: Long, overlayAssetIds: List<Long>): CameraWorkflow {
        val background = AssetNode(id = "background", assetId = backgroundAssetId)
        val person = SubjectNode(id = "person")
        val nodes = mutableListOf<WorkflowNode>(
            background,
            person,
            BlendNode(
                id = "person_over_background",
                inputs = listOf(background.id, person.id),
            ),
        )
        var currentOutput = "person_over_background"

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
