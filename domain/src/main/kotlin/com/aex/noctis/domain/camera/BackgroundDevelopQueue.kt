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
 * - Synchronizes in-flight counter & `_pendingCount` under [countLock] so progress rings never race.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BackgroundDevelopQueue(
    private val scope: CoroutineScope,
    private val maxPendingJobs: Int = DEFAULT_MAX_PENDING_JOBS,
    private val workerDispatcher: CoroutineDispatcher = Dispatchers.Default.limitedParallelism(1)
) {
    private val safeMaxJobs = maxPendingJobs.coerceAtLeast(1)
    private val countLock = Any()
    private var inFlightCount = 0
    private val serialMutex = Mutex()

    private val _pendingCount = MutableStateFlow(0)
    val pendingCount: StateFlow<Int> = _pendingCount.asStateFlow()

    private val _results = MutableSharedFlow<DevelopResult>(extraBufferCapacity = 8)
    val results: SharedFlow<DevelopResult> = _results.asSharedFlow()

    fun tryEnqueue(developBlock: suspend () -> MediaUri?): Boolean {
        synchronized(countLock) {
            if (inFlightCount >= safeMaxJobs) return false
            inFlightCount++
            _pendingCount.value = inFlightCount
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
                synchronized(countLock) {
                    inFlightCount = (inFlightCount - 1).coerceAtLeast(0)
                    _pendingCount.value = inFlightCount
                }
                _results.tryEmit(DevelopResult(savedUri = savedUri, succeeded = savedUri != null))
            }
        }
        return true
    }

    companion object {
        const val DEFAULT_MAX_PENDING_JOBS: Int = 3
    }
}
