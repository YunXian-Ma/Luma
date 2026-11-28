package com.luma.core.model.work

enum class AssetRole(val code: Int) {
    INPUT(1), OUTPUT(2);

    companion object {
        fun from(code: Int) = entries.first { it.code == code }
    }
}
