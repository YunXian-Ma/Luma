package com.luma.core.model.media

enum class OriginKind(val code: Int) {
    CAMERA(0), PICKER(1), GENERATED(2);

    companion object {
        fun from(code: Int) = entries.first { it.code == code }
    }
}
