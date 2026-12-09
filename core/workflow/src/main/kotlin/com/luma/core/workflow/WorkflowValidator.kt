package com.luma.core.workflow

import com.luma.core.common.LumaError
import com.luma.core.common.fail

/** 工作流校验失败的错误码枚举。 */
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

/** 单条工作流校验问题，包含错误码 [code] 与关联的节点 ID [nodeId]（若为全局问题则为 null）。 */
data class WorkflowIssue(val code: WorkflowIssueCode, val nodeId: String?)

/** 判断浮点数是否为有限值且落在闭区间 `[min, max]` 内。 */
private fun Float.isInRange(min: Float, max: Float): Boolean = !isNaN() && !isInfinite() && this in min..max

/** 按照设计文档第 5.3 节的规则校验 [CameraWorkflow]；校验方法本身不抛异常。 */
object WorkflowValidator {
    /**
     * 校验工作流并返回所有发现的 [WorkflowIssue]；空列表表示校验通过。
     */
    fun validate(workflow: CameraWorkflow, knownAssetIds: Set<Long>): List<WorkflowIssue> {
        if (workflow.mode == CameraWorkflowMode.AI_CREATIVE) {
            // AI_CREATIVE 模式不允许包含本地节点图，重点校验参考图、提示词包键名与精灵图参数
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
                    // 帧宽高要么同时省略，要么同时落在 32..2048 像素区间内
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
        // 检查全局节点数与素材节点数上限
        if (nodes.size > WorkflowLimits.MAX_NODES) issues += WorkflowIssue(WorkflowIssueCode.TOO_MANY_NODES, null)

        val assetNodeCount = nodes.count { it is AssetNode }
        if (assetNodeCount > WorkflowLimits.MAX_ASSETS_PER_CAMERA) {
            issues += WorkflowIssue(WorkflowIssueCode.TOO_MANY_ASSETS, null)
        }

        val seenIds = mutableSetOf<String>()
        val nodeById = mutableMapOf<String, WorkflowNode>()
        // 只有已被遍历处理过的节点 ID 才允许被后续节点引用，因此前向引用或不存在的 ID 都会被判定为 UNKNOWN_INPUT（保证拓扑有序无环）。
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

    /** 校验工作流，若存在任何问题则抛出 [LumaError.WORKFLOW_INVALID]。 */
    fun requireValid(workflow: CameraWorkflow, knownAssetIds: Set<Long>) {
        if (validate(workflow, knownAssetIds).isNotEmpty()) fail(LumaError.WORKFLOW_INVALID)
    }
}

/** 提示词包键名格式约束：1~80 个小写字母、数字或连字符。 */
private val PROMPT_PACK_KEY = Regex("[a-z0-9-]{1,80}")

/** 按节点类型校验输入数量/类型以及参数合法范围。 */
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
                // 光晕节点只能接在 SubjectNode 之后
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
