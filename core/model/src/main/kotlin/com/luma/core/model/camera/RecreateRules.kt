package com.luma.core.model.camera

import com.luma.core.model.media.MediaKind

/**
 * 决定 PhotoSet 详情页的相机拨盘针对当前条目媒体类型提供哪些“二次创作”相机。
 */
object RecreateRules {
    /**
     * 判断给定 [camera] 是否支持对 [source] 类型的媒体进行二次创作。
     *
     * 用户自定义相机与 GIF 源媒体不支持二次创作；视频仅支持 GIF/切图/抠图，静态图支持 AI/切图/抠图。
     */
    fun canRecreate(camera: CameraProfile, source: MediaKind): Boolean {
        if (camera.isUserCreated || source == MediaKind.GIF) return false
        return when {
            camera.kind == CameraKind.GIF -> source == MediaKind.VIDEO
            camera.kind == CameraKind.SPLIT -> true
            camera.key == BuiltInCameraKey.CUTOUT -> true
            // 资源包 AI 相机与贴纸相机均用于对静态照片进行二次渲染。
            camera.kind == CameraKind.AI -> source == MediaKind.IMAGE
            else -> false
        }
    }
}
