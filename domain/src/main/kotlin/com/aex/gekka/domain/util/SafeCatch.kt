package com.aex.gekka.domain.util

import kotlinx.coroutines.CancellationException

/**
 * Rethrows [CancellationException] so structured coroutine cancellation is never swallowed.
 */
fun Throwable.rethrowIfCancellation() {
    if (this is CancellationException) throw this
}

/**
 * Executes [block] and wraps the outcome in [Result], catching only [Exception] so fatal JVM
 * [Error]s (e.g. [OutOfMemoryError], [StackOverflowError], [AssertionError]) propagate cleanly.
 *
 * Note: [kotlinx.coroutines.TimeoutCancellationException] is a subclass of [CancellationException]
 * and is always rethrown rather than returned as [Result.failure].
 */
inline fun <T> runSuspendCatching(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: Exception) {
    e.rethrowIfCancellation()
    Result.failure(e)
}
