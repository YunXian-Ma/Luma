package com.luma.core.data.di

import com.luma.core.creation.provider.ImageModelProfiles
import com.luma.core.data.repository.AlbumRepository
import com.luma.core.data.repository.AssetManager
import com.luma.core.data.repository.CameraPackUnlocker
import com.luma.core.data.repository.CameraRepository
import com.luma.core.data.repository.MediaRepository
import com.luma.core.data.repository.PhotoSetRepository
import com.luma.core.data.repository.WorkRepository
import com.luma.core.image.workflow.SubjectSegmenter
import com.luma.core.storage.LumaFileStore
import kotlinx.coroutines.flow.StateFlow

/** 由 `:app` 注入并传递给各功能模块的手动依赖注入图（feature 层不直接依赖 `:app`）。 */
interface LumaGraph {
    /** 媒体资产仓库，管理拍摄/导入/生成的照片与视频及缩略图。 */
    val media: MediaRepository

    /** 相机预设仓库，管理内置及自定义相机的增删改查。 */
    val cameras: CameraRepository

    /** 相机扩展包解锁器，负责校验并激活相机包兑换码。 */
    val cameraPackUnlocker: CameraPackUnlocker

    /** 创作任务仓库，管理后台加工任务的入队、状态流转与重试。 */
    val works: WorkRepository

    /** 照片集（胶卷/相册组）仓库。 */
    val photoSets: PhotoSetRepository

    /** 自定义相簿仓库。 */
    val albums: AlbumRepository

    /** 应用私有文件存储管理器。 */
    val store: LumaFileStore

    /** 相机包静态资源（LUT、贴纸、参考图、提示词等）管理器。 */
    val assets: AssetManager

    /** 本地人像/主体分割器。 */
    val subjectSegmenter: SubjectSegmenter

    /** 当前构建是否已配置远程图像模型能力。 */
    val remoteAiAvailable: Boolean

    /** 用户是否已授权使用远程 AI 图像处理的状态流。 */
    val remoteAiConsent: StateFlow<Boolean>

    /** 远程图像模型端点配置状态流。 */
    val imageModelProfiles: StateFlow<ImageModelProfiles>

    /** 更新用户对远程 AI 图像处理的授权状态。 */
    suspend fun updateRemoteAiConsent(enabled: Boolean): Boolean

    /** 更新并持久化远程图像模型端点配置。 */
    suspend fun updateImageModelProfiles(previous: ImageModelProfiles, next: ImageModelProfiles): Boolean
}
