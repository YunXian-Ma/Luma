package com.luma.core.workflow

import com.luma.core.common.LumaError
import com.luma.core.common.fail

enum class WorkflowIssueCode {
    EMPTY,
    MISSING_REFERENCE_IMAGE,
    UNKNOWN_REFERENCE_IMAGE,
    INVALID_PROMPT_PACK_KEY,
    INVALID_OUTPUT_CONFIGURATION,
    AI_CREATIVE_HAS_WORKFLOW_NODES,
    TOO_MANY_NODES,
    TOO_MANY_ASSETS,
    DUPLICATE_ID,
    UNKNOWN_INPUT,
    WRONG_INPUT_COUNT,
    WRONG_INPUT_TYPE,
    UNKNOWN_ASSET,
    PARAM_OUT_OF_RANGE,
    MISSING_OUTPUT,
}

data class WorkflowIssue(val code: WorkflowIssueCode, val nodeId: String?)

private fun Float.isInRange(min: Float, max: Float): Boolean = !isNaN() && !isInfinite() && this in min..max

/** Validates a [CameraWorkflow] against the rules in design section 5.3; never throws. */
object WorkflowValidator {
    fun validate(workflow: CameraWorkflow, knownAssetIds: Set<Long>): List<WorkflowIssue> {
        if (workflow.mode == CameraWorkflowMode.AI_CREATIVE) {
            return buildList {
                val referenceImageAssetId = workflow.referenceImageAssetId
                if (referenceImageAssetId != null && referenceImageAssetId !in knownAssetIds) {
                    add(WorkflowIssue(WorkflowIssueCode.UNKNOWN_REFERENCE_IMAGE, null))
                }
                val promptPackKey = workflow.promptPackKey
                if (promptPackKey != null && !PROMPT_PACK_KEY.matches(promptPackKey)) {
                    add(WorkflowIssue(WorkflowIssueCode.INVALID_PROMPT_PACK_KEY, null))
                }
                if (workflow.shouldIncludeReferenceImage && referenceImageAssetId == null) {
                    add(WorkflowIssue(WorkflowIssueCode.MISSING_REFERENCE_IMAGE, null))
                }
                if (workflow.shouldSplitSpriteSheet && workflow.sprite == null) {
                    add(WorkflowIssue(WorkflowIssueCode.INVALID_OUTPUT_CONFIGURATION, null))
                }
                if (workflow.nodes.isNotEmpty()) {
                    add(WorkflowIssue(WorkflowIssueCode.AI_CREATIVE_HAS_WORKFLOW_NODES, null))
                }
                workflow.sprite?.let { sheet ->
                    val validSize = (sheet.frameWidth == null && sheet.frameHeight == null) ||
                        (sheet.frameWidth in 32..2048 && sheet.frameHeight in 32..2048)
                    if (sheet.rows !in 1..6 || sheet.columns !in 1..6 || sheet.frameCount !in 2..30 || sheet.frameMs !in 40..1000 || !validSize) {
                        add(WorkflowIssue(WorkflowIssueCode.PARAM_OUT_OF_RANGE, null))
                    }
                }
            }
        }

        val nodes = workflow.nodes
        if (nodes.isEmpty()) return listOf(WorkflowIssue(WorkflowIssueCode.EMPTY, null))

        val issues = mutableListOf<WorkflowIssue>()
        if (nodes.size > WorkflowLimits.MAX_NODES) issues += WorkflowIssue(WorkflowIssueCode.TOO_MANY_NODES, null)

        val assetNodeCount = nodes.count { it is AssetNode }
        if (assetNodeCount > WorkflowLimits.MAX_ASSETS_PER_CAMERA) {
            issues += WorkflowIssue(WorkflowIssueCode.TOO_MANY_ASSETS, null)
        }

        val seenIds = mutableSetOf<String>()
        val nodeById = mutableMapOf<String, WorkflowNode>()
        // Ids become referenceable only once their node has been processed, so a reference to a
        // not-yet-seen id (whether it appears later or never) is rejected as UNKNOWN_INPUT.
        val availableIds = mutableSetOf(PHOTO)

        for (node in nodes) {
            if (!seenIds.add(node.id)) {
                issues += WorkflowIssue(WorkflowIssueCode.DUPLICATE_ID, node.id)
            } else {
                nodeById[node.id] = node
            }

            for (inputId in node.inputs) {
                if (inputId != PHOTO && inputId !in availableIds) {
                    issues += WorkflowIssue(WorkflowIssueCode.UNKNOWN_INPUT, node.id)
                }
            }

            issues += node.ownIssues(nodeById, knownAssetIds)
            availableIds += node.id
        }

        if (nodes.none { it.id == workflow.output }) issues += WorkflowIssue(WorkflowIssueCode.MISSING_OUTPUT, null)

        return issues
    }

    fun requireValid(workflow: CameraWorkflow, knownAssetIds: Set<Long>) {
        if (validate(workflow, knownAssetIds).isNotEmpty()) fail(LumaError.WORKFLOW_INVALID)
    }
}

private val PROMPT_PACK_KEY = Regex("[a-z0-9-]{1,80}")

/** Per-node-type input count/type and parameter range checks. */
private fun WorkflowNode.ownIssues(nodeById: Map<String, WorkflowNode>, knownAssetIds: Set<Long>): List<WorkflowIssue> {
    val issues = mutableListOf<WorkflowIssue>()
    when (this) {
        is SubjectNode -> when {
            inputs.size != 1 -> issues += WorkflowIssue(WorkflowIssueCode.WRONG_INPUT_COUNT, id)
            inputs[0] != PHOTO -> issues += WorkflowIssue(WorkflowIssueCode.WRONG_INPUT_TYPE, id)
        }

        is AssetNode -> {
            if (inputs.isNotEmpty()) issues += WorkflowIssue(WorkflowIssueCode.WRONG_INPUT_COUNT, id)
            if (assetId !in knownAssetIds) issues += WorkflowIssue(WorkflowIssueCode.UNKNOWN_ASSET, id)
        }

        is GlowNode -> {
            when {
                inputs.size != 1 -> issues += WorkflowIssue(WorkflowIssueCode.WRONG_INPUT_COUNT, id)
                nodeById[inputs[0]] !is SubjectNode -> issues += WorkflowIssue(WorkflowIssueCode.WRONG_INPUT_TYPE, id)
            }
            if (!radius.isInRange(0.005f, 0.15f) || !strength.isInRange(0f, 1f)) {
                issues += WorkflowIssue(WorkflowIssueCode.PARAM_OUT_OF_RANGE, id)
            }
        }

        is BlendNode -> {
            if (inputs.size != 2) issues += WorkflowIssue(WorkflowIssueCode.WRONG_INPUT_COUNT, id)
            val paramsValid = opacity.isInRange(0f, 1f) &&
                anchorX.isInRange(0f, 1f) &&
                anchorY.isInRange(0f, 1f) &&
                scale.isInRange(0.05f, 4f) &&
                rotationDeg.isInRange(-180f, 180f)
            if (!paramsValid) issues += WorkflowIssue(WorkflowIssueCode.PARAM_OUT_OF_RANGE, id)
        }

        is GradeNode -> if (inputs.size != 1) issues += WorkflowIssue(WorkflowIssueCode.WRONG_INPUT_COUNT, id)
    }
    return issues
}
