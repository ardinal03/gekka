package com.aex.gekka.domain.camera

import com.aex.gekka.domain.model.MediaUri
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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

    @Test
    fun `rejects enqueue on cancelled scope and flushes queued jobs waiting on serialMutex safely`() = runBlocking {
        withTimeout(5_000L) {
            val hostScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            val queue = BackgroundDevelopQueue(scope = hostScope, maxPendingJobs = 2)
            val job1Started = CompletableDeferred<Unit>()
            val gate = CompletableDeferred<Unit>()
            val results = mutableListOf<DevelopResult>()
            val collectorJob = launch(start = CoroutineStart.UNDISPATCHED) {
                queue.results.take(2).toList(results)
            }

            assertTrue(
                queue.tryEnqueue {
                    job1Started.complete(Unit)
                    gate.await()
                    MediaUri("content://media/first")
                }
            )
            assertTrue(
                queue.tryEnqueue {
                    MediaUri("content://media/second")
                }
            )

            job1Started.await()
            // Cancel host scope while job #2 is queued behind job #1 on serialMutex
            hostScope.cancel()
            // Further enqueues after cancel must be rejected without leaking pendingCount
            assertFalse(queue.tryEnqueue { MediaUri("content://media/third") })

            gate.complete(Unit)
            collectorJob.join()

            assertEquals(0, queue.pendingCount.value)
            assertEquals(2, results.size)
            assertTrue(results.all { it.succeeded })
        }
    }
}
