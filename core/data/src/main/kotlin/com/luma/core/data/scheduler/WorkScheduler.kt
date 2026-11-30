package com.luma.core.data.scheduler

/** Hands a processing work to a background executor (WorkManager in :service:worker). */
interface WorkScheduler {
    fun enqueue(workId: Long)
}
