package com.luma.core.model.camera

enum class CameraKind(val code: Int) {
    STANDARD(0), EFFECT(1), AI(2), GIF(3), SPLIT(4), VIDEO(5);

    companion object {
        fun from(code: Int) = entries.first { it.code == code }
    }
}
