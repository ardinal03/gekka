package com.aex.noctis.domain.camera

import com.aex.noctis.domain.model.MediaUri
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger

data class DevelopResult(
    val savedUri: MediaUri?,
    val succeeded: Boolean
)

/**
 * Bounded serial background develop queue (`maxPendingJobs = 3` default per ADR-019):
 * - Releases the camera shutter immediately after raw Camera2 JPEG acquisition while GPU grading,
 *   Date Stamp, Signature Frame, and MediaStore persistence execute serially in the background.
 * - Uses `NonCancellable` inside the app-scoped worker so queued photos flush safely if the user
 *   navigates away or backgrounds the app mid-develop.
 * - Enforces strict bounded capacity to prevent 12MP ARGB_8888 OOM spikes.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BackgroundDevelopQueue(
    private val scope: CoroutineScope,
    private val maxPendingJobs: Int = DEFAULT_MAX_PENDING_JOBS,
    private val workerDispatcher: CoroutineDispatcher = Dispatchers.Default.limitedParallelism(1)
) {
    private val safeMaxJobs = maxPendingJobs.coerceAtLeast(1)
    private val inFlight = AtomicInteger(0)
    private val serialMutex = Mutex()

    private val _pendingCount = MutableStateFlow(0)
    val pendingCount: StateFlow<Int> = _pendingCount.asStateFlow()

    private val _results = MutableSharedFlow<DevelopResult>(extraBufferCapacity = 8)
    val results: SharedFlow<DevelopResult> = _results.asSharedFlow()

    fun tryEnqueue(developBlock: suspend () -> MediaUri?): Boolean {
        while (true) {
            val current = inFlight.get()
            if (current >= safeMaxJobs) return false
            if (inFlight.compareAndSet(current, current + 1)) {
                _pendingCount.value = current + 1
                break
            }
        }

        scope.launch(workerDispatcher) {
            var savedUri: MediaUri? = null
            try {
                serialMutex.withLock {
                    savedUri = withContext(NonCancellable) {
                        runCatching { developBlock() }.getOrNull()
                    }
                }
            } finally {
                val remaining = inFlight.decrementAndGet().coerceAtLeast(0)
                _pendingCount.value = remaining
                _results.tryEmit(DevelopResult(savedUri = savedUri, succeeded = savedUri != null))
            }
        }
        return true
    }

    companion object {
        const val DEFAULT_MAX_PENDING_JOBS: Int = 3
    }
}
