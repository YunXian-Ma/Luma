package com.luma.core.model.camera

/**
 * 相机配置领域模型，对应数据库 `camera_profile` 表，描述内置相机与用户自定义相机的完整元数据。
 */
data class CameraProfile(
    /** 相机配置主键 ID。 */
    val id: Long,
    /** 相机唯一标识键（内置相机对应 [BuiltInCameraKey] 等）。 */
    val key: String,
    /** 是否由用户通过本地相机工坊创建。 */
    val isUserCreated: Boolean,
    /** 相机类型（标准、特效、AI、GIF、切图或视频）。 */
    val kind: CameraKind,
    /** 默认相机名称（用户自定义相机直接使用该字段，内置相机通常由 `core:ui` 按 `key` 本地化）。 */
    val name: String,
    /** 相机简介，可能为 null。 */
    val description: String?,
    /** AI 相机或自定义相机关联的提示词文本。 */
    val prompt: String?,
    /** 相机参数配置 JSON 字符串（如 [EffectConfig] 序列化结果）。 */
    val configJson: String,
    /** 在拨盘与列表中的排序权重。 */
    val sortOrder: Int,
    /** 是否已启用（仅已解锁的相机才可启用并出现在拍摄拨盘上）。 */
    val isEnabled: Boolean,
    /** 是否已解锁。 */
    val isUnlocked: Boolean,
    /** 封面预览图 URI（当前指向 APK 内置资产，后续可扩展为下载 URL）；为 null 时回退到渐变图标。 */
    val previewRef: String? = null,
    /** 按语言标签索引的多语言显示标签，解析自 `camera_profile.labels_json`。 */
    val labels: Map<String, CameraLabel> = emptyMap(),
    /** 所属系统分类 ID，逻辑关联 `camera_category.camera_category_id`。 */
    val categoryId: Long? = null,
) {
    /** 获取指定语言 [language]（如 `"zh"`、`"en"`）的展示标签，依次回退到 `"en"` 与首个可用条目；无记录时返回 null。 */
    fun labelFor(language: String): CameraLabel? = labels[language] ?: labels["en"] ?: labels.values.firstOrNull()
}
