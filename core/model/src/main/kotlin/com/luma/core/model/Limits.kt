package com.luma.core.model

/** 全局文本长度上限配置，用于相机命名、提示词与相册名称校验。 */
object Limits {
    /** 相机名称最大字符数。 */
    const val CAMERA_NAME_MAX = 18
    /** 自定义相机提示词最大字符数。 */
    const val PROMPT_MAX = 120
    /** 用户相册名称最大字符数。 */
    const val ALBUM_NAME_MAX = 18
}
