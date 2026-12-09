package com.luma.core.model.media

/**
 * 媒体资产的来源分类，整数编码 [code] 对应数据库 `media_asset.origin_kind`。
 */
enum class OriginKind(val code: Int) {
    /** 应用内相机直接拍摄或录制的原片。 */
    CAMERA(0),
    /** 通过系统相册选择器导入并复制到私有存储的媒体。 */
    PICKER(1),
    /** 由创作任务（如 AI 重绘、切图、GIF 合成）生成的结果。 */
    GENERATED(2);

    companion object {
        /** 根据数据库整数编码还原 [OriginKind]。 */
        fun from(code: Int) = entries.first { it.code == code }
    }
}
