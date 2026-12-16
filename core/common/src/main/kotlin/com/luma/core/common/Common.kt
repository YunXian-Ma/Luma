package com.luma.core.common

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/** 可替换的协程调度器接口，便于在单元测试中注入测试调度器。 */
interface DispatcherProvider {
    val io: CoroutineDispatcher
    val default: CoroutineDispatcher
}

/** 默认的协程调度器实现，委托给标准 [Dispatchers.IO] 与 [Dispatchers.Default]。 */
object DefaultDispatchers : DispatcherProvider {
    override val io: CoroutineDispatcher = Dispatchers.IO
    override val default: CoroutineDispatcher = Dispatchers.Default
}

/** 领域层统一操作结果封装，避免在业务边界散落原始异常。 */
sealed interface LumaResult<out T> {
    data class Ok<T>(val value: T) : LumaResult<T>
    data class Err(val error: LumaError, val cause: Throwable? = null) : LumaResult<Nothing>
}

/** 执行 [block] 并捕获非取消异常为 [LumaResult.Err]；协程取消异常会正常透传。 */
inline fun <T> runLuma(block: () -> T): LumaResult<T> = try {
    LumaResult.Ok(block())
} catch (e: kotlin.coroutines.cancellation.CancellationException) {
    throw e
} catch (e: Exception) {
    LumaResult.Err(e.lumaError, e)
}

/** 返回当前 UTC 毫秒级时间戳。 */
fun nowMillis(): Long = System.currentTimeMillis()

/** 将毫秒时长格式化为录屏角标使用的分秒文本，例如 61_500 -> "01:01"。 */
fun formatDuration(ms: Long): String {
    val total = ms / 1000
    return "%02d:%02d".format(total / 60, total % 60)
}
