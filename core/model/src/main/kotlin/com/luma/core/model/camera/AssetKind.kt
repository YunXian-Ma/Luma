package com.luma.core.model.camera

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Kind of an AI-generated `camera_asset` row; code mirrors camera_asset.kind in schema.sql. */
@Serializable
enum class AssetKind(val code: Int) {
    @SerialName("background") BACKGROUND(0),
    @SerialName("decoration") DECORATION(1),
    @SerialName("glow_texture") GLOW_TEXTURE(2);

    companion object {
        fun from(code: Int): AssetKind = entries.first { it.code == code }
    }
}
