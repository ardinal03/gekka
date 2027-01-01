package com.aex.gekka.domain.util

import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeCatchTest {

    @Test(expected = CancellationException::class)
    fun `rethrowIfCancellation rethrows CancellationException`() {
        CancellationException("cancelled").rethrowIfCancellation()
    }

    @Test
    fun `rethrowIfCancellation ignores non-cancellation throwables`() {
        IllegalStateException("boom").rethrowIfCancellation()
    }

    @Test(expected = CancellationException::class)
    fun `runSuspendCatching rethrows CancellationException`() {
        runSuspendCatching { throw CancellationException("job cancelled") }
    }

    @Test
    fun `runSuspendCatching wraps non-cancellation failure`() {
        val result = runSuspendCatching<Int> { throw IllegalArgumentException("bad input") }
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
    }

    @Test
    fun `runSuspendCatching returns success value`() {
        val result = runSuspendCatching { 42 }
        assertTrue(result.isSuccess)
        assertEquals(42, result.getOrNull())
    }
}
