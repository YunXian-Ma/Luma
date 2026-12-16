package com.luma.core.model.work

/**
 * 个人主页展示的摄影师创作统计汇总。
 */
data class StudioStats(
    /** 相机拍摄与相册导入的原片总数。 */
    val photos: Int = 0,
    /** 已完成的 AI 创作作品数（包含 AI 静图与 AI 动图）。 */
    val aiWorks: Int = 0,
    /** 媒体库中全部 GIF 数量（包含拍摄与合成生成）。 */
    val gifs: Int = 0,
)
