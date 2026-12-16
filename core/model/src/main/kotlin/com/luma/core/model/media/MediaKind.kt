package com.luma.core.model.media

/**
 * 媒体资产类型枚举，整数编码 [code] 与 `docs/database/schema.sql` 严格一致。
 */
enum class MediaKind(val code: Int) {
    /** 静态图片。 */
    IMAGE(1),
    /** 视频文件。 */
    VIDEO(2),
    /** GIF 动图。 */
    GIF(3);

    companion object {
        /** 根据数据库整数编码还原 [MediaKind]。 */
        fun from(code: Int) = entries.first { it.code == code }
    }
}
