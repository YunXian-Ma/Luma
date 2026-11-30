package com.luma.service.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.luma.core.data.processor.WorkProcessor

/** Supplies the processor to workers; set once by LumaApplication before any work runs. */
object WorkerDependencies {
    @Volatile
    var processor: WorkProcessor? = null
}

class CreateWorkWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getLong(KEY_WORK_ID, -1L)
        val processor = WorkerDependencies.processor
        if (id < 0 || processor == null) return Result.failure()
        return runCatching { processor.process(id) }
            .fold(onSuccess = { Result.success() }, onFailure = { if (runAttemptCount < 2) Result.retry() else Result.failure() })
    }

    companion object {
        const val KEY_WORK_ID = "work_id"
    }
}
