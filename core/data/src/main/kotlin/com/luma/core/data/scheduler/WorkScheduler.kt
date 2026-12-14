package com.luma.core.data.scheduler

/** 将后台加工任务提交给后台执行器（在 `:service:worker` 中由 WorkManager 实现）。 */
interface WorkScheduler {
    /** 将指定 ID 的创作任务加入后台执行队列。 */
    fun enqueue(workId: Long, replaceFinishedAttempt: Boolean = false)
}
