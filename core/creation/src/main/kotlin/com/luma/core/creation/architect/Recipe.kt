package com.luma.core.creation.architect

import com.luma.core.creation.tools.AssetSpec
import com.luma.core.workflow.AssetNode
import com.luma.core.workflow.CameraWorkflow
import kotlinx.serialization.Serializable

/**
 * A canned answer for [ScriptedArchitect]: a [workflow] plus the [assets] it needs. In [workflow],
 * every [AssetNode.assetId] is a 0-based index into [assets]; [ScriptedArchitect] swaps these for
 * the real ids returned by `generate_asset` once it has called it for every entry.
 */
@Serializable
data class Recipe(
    val id: String,
    val keywords: List<String>,
    val name: String,
    val description: String,
    val assets: List<AssetSpec>,
    val workflow: CameraWorkflow,
)

/** Replaces every placeholder [AssetNode.assetId] (an index into [assetIds]) with the real id at that index. */
internal fun CameraWorkflow.remapAssetIds(assetIds: List<Long>): CameraWorkflow =
    copy(nodes = nodes.map { node -> if (node is AssetNode) node.copy(assetId = assetIds[node.assetId.toInt()]) else node })
