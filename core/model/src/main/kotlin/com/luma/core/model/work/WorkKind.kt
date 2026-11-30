package com.luma.core.model.work

enum class WorkKind(val code: Int) {
    CAMERA_PHOTO(0), AI_STILL(1), AI_MOTION(2), GIF(3), IMAGE_SPLIT(4), VIDEO(5), VIDEO_FRAMES(6), ACTION_SEQUENCE(7);

    companion object {
        fun from(code: Int) = entries.first { it.code == code }
    }
}
