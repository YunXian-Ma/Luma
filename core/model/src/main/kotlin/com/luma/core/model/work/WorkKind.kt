package com.luma.core.model.work

fun workKindName(kind: WorkKind): String = when (kind) {
    WorkKind.CAMERA_PHOTO -> "相机照片"
    WorkKind.GIF -> "GIF 动图"
    WorkKind.IMAGE_SPLIT -> "图片切块"
    WorkKind.VIDEO -> "视频"
    WorkKind.VIDEO_FRAMES -> "视频抽帧"
    WorkKind.ACTION_SEQUENCE -> "动作序列"
    WorkKind.AI_STILL, WorkKind.AI_MOTION -> "AI 作品"
}

enum class WorkKind(val code: Int) {
    CAMERA_PHOTO(0), AI_STILL(1), AI_MOTION(2), GIF(3), IMAGE_SPLIT(4), VIDEO(5), VIDEO_FRAMES(6), ACTION_SEQUENCE(7);

    companion object {
        fun from(code: Int) = entries.first { it.code == code }
    }
}
