package com.luma.service.worker

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.luma.core.data.scheduler.WorkScheduler

/** 基于 `WorkManager` 的创作任务调度器实现，按任务 ID 去重入队。 */
class WorkManagerScheduler(context: Context) : WorkScheduler {
    private val wm = WorkManager.getInstance(context.applicationContext)

    /** 将指定 [workId] 对应的创作任务加入唯一后台工作队列；若同 ID 任务已在队列则保持现有任务。 */
    override fun enqueue(workId: Long, replaceFinishedAttempt: Boolean) {
        val req = OneTimeWorkRequestBuilder<CreateWorkWorker>()
            .setInputData(workDataOf(CreateWorkWorker.KEY_WORK_ID to workId))
            .build()
        val policy = if (replaceFinishedAttempt) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
        wm.enqueueUniqueWork("luma-work-$workId", policy, req)
    }
}
