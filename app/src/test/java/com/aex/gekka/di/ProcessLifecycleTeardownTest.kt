package com.aex.gekka.di

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.aex.gekka.engine.camera.GekkaShutterSound
import com.aex.gekka.ui.FakeVideoRecorderGateway
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProcessLifecycleTeardownTest {

    @Test
    fun `ProcessHardwareLifecycleObserver tears down onStop and warms up onStart cleanly`() {
        val context = RuntimeEnvironment.getApplication()
        val shutterSound = GekkaShutterSound(context)
        val recorder = FakeVideoRecorderGateway()
        val observer = ProcessHardwareLifecycleObserver(shutterSound, recorder)

        val owner = object : LifecycleOwner {
            private val registry = LifecycleRegistry(this)
            override val lifecycle: Lifecycle get() = registry
        }

        observer.onStart(owner)
        observer.onStop(owner)
        observer.onStart(owner)
        shutterSound.release()
    }

    @Test
    fun `DispatcherModule ApplicationScope handles uncaught exceptions without cancelling sibling jobs`() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val appScope = DispatcherModule.provideApplicationScope(dispatcher)
            var siblingRan = false

            appScope.launch {
                error("simulated uncaught coroutine failure")
            }
            appScope.launch {
                siblingRan = true
            }
            advanceUntilIdle()
            assertTrue(siblingRan)
        }
}
