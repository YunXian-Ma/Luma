package com.luma.core.workflow

/** 单台相机工作流的上限常量，由 [WorkflowValidator] 负责校验。 */
object WorkflowLimits {
    /** 单个工作流允许的最大节点数。 */
    const val MAX_NODES = 12
    /** 单台相机允许绑定的最大素材节点数。 */
    const val MAX_ASSETS_PER_CAMERA = 8
}
