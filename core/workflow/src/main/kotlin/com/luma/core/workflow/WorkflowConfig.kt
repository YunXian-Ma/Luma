package com.luma.core.workflow

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Strict codec for workflows saved in camera_profile.config_json; rejects anything unexpected. */
val WorkflowJson = Json {
    ignoreUnknownKeys = false
    encodeDefaults = true
    classDiscriminator = "type"
}

@Serializable
private data class WorkflowEnvelope(val workflow: CameraWorkflow)

/** Wraps the workflow as {"workflow": {...}} for camera_profile.config_json. */
fun CameraWorkflow.toConfigJson(): String = WorkflowJson.encodeToString(WorkflowEnvelope.serializer(), WorkflowEnvelope(this))

/** Parses config_json; returns null if it has no "workflow" key or doesn't strictly match the format. */
fun parseWorkflow(configJson: String): CameraWorkflow? =
    runCatching { WorkflowJson.decodeFromString(WorkflowEnvelope.serializer(), configJson).workflow }.getOrNull()
