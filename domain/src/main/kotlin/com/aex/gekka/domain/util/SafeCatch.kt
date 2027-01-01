package com.aex.gekka.domain.util

import kotlinx.coroutines.CancellationException

/**
 * Rethrows [CancellationException] so structured coroutine cancellation is never swallowed.
 */
fun Throwable.rethrowIfCancellation() {
    if (this is CancellationException) throw this
}

/**
 * Executes [block] and wraps the outcome in [Result], always rethrowing [CancellationException].
 */
inline fun <T> runSuspendCatching(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (t: Throwable) {
    t.rethrowIfCancellation()
    Result.failure(t)
}
