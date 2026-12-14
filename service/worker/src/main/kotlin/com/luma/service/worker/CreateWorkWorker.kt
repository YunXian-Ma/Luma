package com.luma.service.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.luma.core.data.processor.WorkProcessor

/** 为 `WorkManager` Worker 提供业务处理器依赖；由 `LumaApplication` 在任何任务执行前初始化。 */
object WorkerDependencies {
    @Volatile
    var processor: WorkProcessor? = null
}

/** 执行后台创作生成任务（如动图、拼图、自定义相册输出）的 `CoroutineWorker`。 */
class CreateWorkWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getLong(KEY_WORK_ID, -1L)
        val processor = WorkerDependencies.processor
        if (id < 0 || processor == null) return Result.failure()
        // 首次/二次失败允许 WorkManager 自动重试，超过两次后标记为最终失败
        return when (processor.process(id, canRetry = runAttemptCount < 2)) {
            WorkProcessor.Outcome.SUCCESS -> Result.success()
            WorkProcessor.Outcome.RETRY -> Result.retry()
            WorkProcessor.Outcome.FAILURE -> Result.failure()
        }
    }

    companion object {
        /** 传入创作任务主键 ID 的 InputData 键名。 */
        const val KEY_WORK_ID = "work_id"
    }
}
