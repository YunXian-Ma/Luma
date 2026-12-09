package com.luma.core.model.work

/**
 * 媒体资产在创作任务关联表（`creative_work_asset`）中的角色，整数编码 [code] 对应数据库定义。
 */
enum class AssetRole(val code: Int) {
    /** 作为创作任务的输入源媒体。 */
    INPUT(1),
    /** 作为创作任务的生成输出媒体。 */
    OUTPUT(2);

    companion object {
        /** 根据数据库整数编码还原 [AssetRole]。 */
        fun from(code: Int) = entries.first { it.code == code }
    }
}
