package com.luma.core.model.work

/**
 * 创作任务生命周期状态，整数编码 [code] 对应数据库 `creative_work.work_status`。
 */
enum class WorkStatus(val code: Int) {
    /** 草稿占位态，尚未提交后台执行。 */
    DRAFT(0),
    /** 正在后台处理中。 */
    PROCESSING(1),
    /** 已成功完成并生成输出资产。 */
    COMPLETED(2),
    /** 执行失败，可通过重试或错误信息排查恢复。 */
    FAILED(3);

    companion object {
        /** 根据数据库整数编码还原 [WorkStatus]。 */
        fun from(code: Int) = entries.first { it.code == code }
    }
}
