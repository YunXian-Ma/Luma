package com.luma.core.model

/** Integer codes mirror docs/database/schema.sql exactly. */
enum class MediaKind(val code: Int) {
    IMAGE(1), VIDEO(2), GIF(3);

    companion object {
        fun from(code: Int) = entries.first { it.code == code }
    }
}

enum class OriginKind(val code: Int) {
    CAMERA(0), PICKER(1), GENERATED(2);

    companion object {
        fun from(code: Int) = entries.first { it.code == code }
    }
}

enum class CameraKind(val code: Int) {
    STANDARD(0), EFFECT(1), AI(2), GIF(3), SPLIT(4), VIDEO(5);

    companion object {
        fun from(code: Int) = entries.first { it.code == code }
    }
}

enum class WorkKind(val code: Int) {
    CAMERA_PHOTO(0), AI_STILL(1), AI_MOTION(2), GIF(3), IMAGE_SPLIT(4), VIDEO(5), VIDEO_FRAMES(6), ACTION_SEQUENCE(7);

    companion object {
        fun from(code: Int) = entries.first { it.code == code }
    }
}

enum class WorkStatus(val code: Int) {
    DRAFT(0), PROCESSING(1), COMPLETED(2), FAILED(3);

    companion object {
        fun from(code: Int) = entries.first { it.code == code }
    }
}

enum class AssetRole(val code: Int) {
    INPUT(1), OUTPUT(2);

    companion object {
        fun from(code: Int) = entries.first { it.code == code }
    }
}
