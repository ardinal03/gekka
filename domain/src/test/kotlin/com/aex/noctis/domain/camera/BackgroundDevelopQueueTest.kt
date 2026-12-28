package com.aex.noctis.domain.camera

import com.aex.noctis.domain.model.MediaUri
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackgroundDevelopQueueTest {

    @Test
    fun `enforces bounded capacity and processes queued develop jobs serially`() = runBlocking {
        withTimeout(5_000L) {
            val queue = BackgroundDevelopQueue(
                scope = this,
                maxPendingJobs = 2
            )
            val gate = CompletableDeferred<Unit>()
            val executionOrder = mutableListOf<Int>()
            val collected = mutableListOf<DevelopResult>()
            val collectorJob = launch(start = CoroutineStart.UNDISPATCHED) {
                queue.results.take(2).toList(collected)
            }

            val accepted1 = queue.tryEnqueue {
                gate.await()
                executionOrder += 1
                MediaUri("content://media/1")
            }
            val accepted2 = queue.tryEnqueue {
                executionOrder += 2
                MediaUri("content://media/2")
            }
            // Queue capacity is 2 -> 3rd concurrent job rejected cleanly for OOM backpressure
            val accepted3 = queue.tryEnqueue {
                executionOrder += 3
                MediaUri("content://media/3")
            }

            assertTrue(accepted1)
            assertTrue(accepted2)
            assertFalse(accepted3)
            assertEquals(2, queue.pendingCount.value)

            gate.complete(Unit)
            collectorJob.join()

            assertEquals(0, queue.pendingCount.value)
            assertEquals(listOf(1, 2), executionOrder)
            assertEquals(2, collected.size)
            assertTrue(collected.all { it.succeeded })
        }
    }
}
