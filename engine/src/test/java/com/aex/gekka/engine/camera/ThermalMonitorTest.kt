package com.aex.gekka.engine.camera

import android.content.Context
import android.content.ContextWrapper
import app.cash.turbine.test
import com.aex.gekka.domain.model.ThermalLevel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class ThermalMonitorTest {

    @Test
    fun `thermalLevel starts at NORMAL and start-stop are safe when PowerManager is unavailable`() = runTest {
        val fakeContext = object : ContextWrapper(null) {
            override fun getApplicationContext(): Context = this
            override fun getSystemService(name: String): Any? = null
        }
        val monitor = ThermalMonitor(fakeContext)

        monitor.thermalLevel.test {
            assertEquals(ThermalLevel.NORMAL, awaitItem())
            monitor.start()
            monitor.stop()
            monitor.stop()
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }
}
