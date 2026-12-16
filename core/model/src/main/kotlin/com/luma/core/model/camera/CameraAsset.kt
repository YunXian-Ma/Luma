package com.luma.core.model.camera

/**
 * 打包或生成的单条相机配套资源，对应数据库 `camera_asset` 表。
 */
data class CameraAsset(
    /** 资源记录主键 ID。 */
    val id: Long,
    /** 关联的相机配置 ID；处于构筑草稿阶段尚未落盘正式相机时可能为 null。 */
    val cameraProfileId: Long?,
    /** 构筑草稿会话键，用于在相机正式保存前绑定临时资源。 */
    val draftKey: String?,
    /** 资源角色分类（背景、装饰、光晕纹理或 AI 参考图）。 */
    val kind: AssetKind,
    /** 资源文件在应用私有存储中的相对路径。 */
    val storagePath: String,
    /** 资源图像宽度（像素）。 */
    val width: Int,
    /** 资源图像高度（像素）。 */
    val height: Int,
    /** 资源语义描述文本。 */
    val description: String,
    /** 渲染适配器标识键，决定管线如何消费该资源。 */
    val adapterKey: String,
    /** 记录创建时间（UTC 纪元毫秒）。 */
    val createdAt: Long,
)
