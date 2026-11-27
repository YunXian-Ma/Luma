package com.luma.core.common

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/** Swappable dispatchers so domain code stays testable. */
interface DispatcherProvider {
    val io: CoroutineDispatcher
    val default: CoroutineDispatcher
}

object DefaultDispatchers : DispatcherProvider {
    override val io: CoroutineDispatcher = Dispatchers.IO
    override val default: CoroutineDispatcher = Dispatchers.Default
}

sealed interface LumaResult<out T> {
    data class Ok<T>(val value: T) : LumaResult<T>
    data class Err(val message: String, val cause: Throwable? = null) : LumaResult<Nothing>
}

inline fun <T> runLuma(block: () -> T): LumaResult<T> = try {
    LumaResult.Ok(block())
} catch (e: kotlin.coroutines.cancellation.CancellationException) {
    throw e
} catch (e: Exception) {
    LumaResult.Err(e.message ?: e::class.java.simpleName, e)
}

fun nowMillis(): Long = System.currentTimeMillis()

/** 61_500 -> "01:01" for the recording badge. */
fun formatDuration(ms: Long): String {
    val total = ms / 1000
    return "%02d:%02d".format(total / 60, total % 60)
}
