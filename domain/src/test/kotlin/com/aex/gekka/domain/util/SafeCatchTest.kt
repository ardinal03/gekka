package com.aex.gekka.domain.util

import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeCatchTest {

    @Test
    fun `catches normal Exception into Result failure`() {
        val result = runSuspendCatching<String> {
            throw IllegalStateException("recoverable")
        }
        assertTrue(result.isFailure)
        assertEquals("recoverable", result.exceptionOrNull()?.message)
    }

    @Test(expected = CancellationException::class)
    fun `rethrows CancellationException`() {
        runSuspendCatching<Unit> {
            throw CancellationException("cancelled")
        }
    }

    @Test(expected = OutOfMemoryError::class)
    fun `rethrows OutOfMemoryError`() {
        runSuspendCatching<Unit> {
            throw OutOfMemoryError("oom")
        }
    }

    @Test(expected = AssertionError::class)
    fun `rethrows AssertionError`() {
        runSuspendCatching<Unit> {
            throw AssertionError("fatal assertion")
        }
    }
}
