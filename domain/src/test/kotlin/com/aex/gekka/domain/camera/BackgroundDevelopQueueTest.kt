package com.aex.gekka.domain.camera

import app.cash.turbine.test
import com.aex.gekka.domain.model.MediaUri
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BackgroundDevelopQueueTest {

    @Test
    fun `enforces bounded capacity and processes queued develop jobs serially`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val queue = BackgroundDevelopQueue(
            scope = this,
            maxPendingJobs = 2,
            workerDispatcher = dispatcher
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
        val accepted3 = queue.tryEnqueue {
            executionOrder += 3
            MediaUri("content://media/3")
        }

        assertTrue(accepted1)
        assertTrue(accepted2)
        assertFalse(accepted3)
        assertEquals(2, queue.pendingCount.value)

        gate.complete(Unit)
        advanceUntilIdle()
        collectorJob.join()

        assertEquals(0, queue.pendingCount.value)
        assertEquals(listOf(1, 2), executionOrder)
        assertEquals(2, collected.size)
        assertTrue(collected.all { it.succeeded && it.error == null })
    }

    @Test
    fun `rejects enqueue on cancelled scope and flushes queued jobs waiting on serialMutex safely`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val hostScope = CoroutineScope(SupervisorJob() + dispatcher)
        val queue = BackgroundDevelopQueue(
            scope = hostScope,
            maxPendingJobs = 2,
            workerDispatcher = dispatcher
        )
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

        runCurrent()
        job1Started.await()
        hostScope.cancel()
        assertFalse(queue.tryEnqueue { MediaUri("content://media/third") })

        gate.complete(Unit)
        advanceUntilIdle()
        collectorJob.join()

        assertEquals(0, queue.pendingCount.value)
        assertEquals(2, results.size)
        assertTrue(results.all { it.succeeded })
    }

    @Test
    fun `propagates exception details via DevelopResult using Turbine and caps maxPendingJobs`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val queue = BackgroundDevelopQueue(
            scope = this,
            maxPendingJobs = 100,
            workerDispatcher = dispatcher
        )

        queue.results.test {
            repeat(BackgroundDevelopQueue.MAX_PENDING_JOBS_CAP) { index ->
                assertTrue(
                    queue.tryEnqueue {
                        if (index == 0) throw IllegalStateException("disk full")
                        MediaUri("content://media/$index")
                    }
                )
            }
            assertFalse(queue.tryEnqueue { MediaUri("content://media/overflow") })

            advanceUntilIdle()

            val first = awaitItem()
            assertFalse(first.succeeded)
            assertNull(first.savedUri)
            assertEquals("disk full", first.error?.message)

            repeat(BackgroundDevelopQueue.MAX_PENDING_JOBS_CAP - 1) {
                val item = awaitItem()
                assertTrue(item.succeeded)
                assertNull(item.error)
            }
            cancelAndIgnoreRemainingEvents()
        }
    }
}
