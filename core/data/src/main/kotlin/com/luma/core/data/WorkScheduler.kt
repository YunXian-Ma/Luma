package com.luma.core.data

/** Hands a processing work to a background executor (WorkManager in :core:worker). */
interface WorkScheduler {
    fun enqueue(workId: Long)
}
