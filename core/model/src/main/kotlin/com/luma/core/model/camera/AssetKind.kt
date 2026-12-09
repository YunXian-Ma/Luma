package com.luma.core.model.camera

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * `camera_asset` 表中相机配套资源的角色分类；整数编码 [code] 与 `docs/database/schema.sql` 中的 `camera_asset.asset_kind` 严格一致。
 */
@Serializable
enum class AssetKind(val code: Int) {
    /** 相机背景图层。 */
    @SerialName("background") BACKGROUND(0),
    /** 贴纸或前景装饰图层。 */
    @SerialName("decoration") DECORATION(1),
    /** 光晕/质感叠加纹理。 */
    @SerialName("glow_texture") GLOW_TEXTURE(2),
    /** AI 重绘参考底图。 */
    @SerialName("ai_reference") AI_REFERENCE(3);

    companion object {
        /** 根据数据库整数编码还原 [AssetKind]。 */
        fun from(code: Int): AssetKind = entries.first { it.code == code }
    }
}
