package com.luma.core.model.work

enum class WorkStatus(val code: Int) {
    DRAFT(0), PROCESSING(1), COMPLETED(2), FAILED(3);

    companion object {
        fun from(code: Int) = entries.first { it.code == code }
    }
}
