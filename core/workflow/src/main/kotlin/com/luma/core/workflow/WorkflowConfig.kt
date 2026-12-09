package com.luma.core.workflow

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 保存在 `camera_profile.config_json` 中的工作流严格编解码器；拒绝任何未预期字段。 */
val WorkflowJson = Json {
    ignoreUnknownKeys = false
    encodeDefaults = true
    classDiscriminator = "type"
}

/** 工作流 JSON 外层包装结构，对应 `{"workflow": {...}}`。 */
@Serializable
private data class WorkflowEnvelope(val workflow: CameraWorkflow)

/** 将工作流包装为 `{"workflow": {...}}` 格式，以便存入 `camera_profile.config_json`。 */
fun CameraWorkflow.toConfigJson(): String = WorkflowJson.encodeToString(WorkflowEnvelope.serializer(), WorkflowEnvelope(this))

/** 解析 `config_json`；若不包含 `workflow` 键或不严格符合格式则返回 null。 */
fun parseWorkflow(configJson: String): CameraWorkflow? =
    runCatching { WorkflowJson.decodeFromString(WorkflowEnvelope.serializer(), configJson).workflow }.getOrNull()
