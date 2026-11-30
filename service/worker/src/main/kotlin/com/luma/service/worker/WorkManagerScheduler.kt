package com.luma.service.worker

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.luma.core.data.scheduler.WorkScheduler

class WorkManagerScheduler(context: Context) : WorkScheduler {
    private val wm = WorkManager.getInstance(context.applicationContext)

    override fun enqueue(workId: Long) {
        val req = OneTimeWorkRequestBuilder<CreateWorkWorker>()
            .setInputData(workDataOf(CreateWorkWorker.KEY_WORK_ID to workId))
            .build()
        wm.enqueueUniqueWork("luma-work-$workId", ExistingWorkPolicy.KEEP, req)
    }
}
