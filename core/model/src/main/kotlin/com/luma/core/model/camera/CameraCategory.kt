package com.luma.core.model.camera

/**
 * 系统预定义的相机分类，对应只读目录分组表 `camera_category`。
 */
data class CameraCategory(
    /** 分类主键 ID。 */
    val id: Long,
    /** 分类唯一标识键。 */
    val key: String,
    /** 展示排序权重（升序）。 */
    val sortOrder: Int,
    /** 按语言标签索引的多语言名称与描述映射。 */
    val labels: Map<String, CameraLabel> = emptyMap(),
) {
    /** 按指定语言 [language] 获取本地化标签，依次回退到 `"en"` 与首个可用条目。 */
    fun labelFor(language: String): CameraLabel? = labels[language] ?: labels["en"] ?: labels.values.firstOrNull()
}
