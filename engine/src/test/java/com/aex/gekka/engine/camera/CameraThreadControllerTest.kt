package com.aex.gekka.engine.camera

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraThreadControllerTest {

    @Test
    fun `acquireSessionToken invalidates previous tokens`() {
        val controller = CameraThreadController()
        val first = controller.acquireSessionToken()
        assertTrue(controller.isCurrentOwner(first))

        val second = controller.acquireSessionToken()
        assertFalse(controller.isCurrentOwner(first))
        assertTrue(controller.isCurrentOwner(second))
    }

    @Test
    fun `postIfAlive returns false before thread started and releaseAsync is idempotent`() {
        val controller = CameraThreadController()
        assertFalse(controller.postIfAlive { })
        assertNull(controller.currentHandler)
        assertNull(controller.currentExecutor)

        controller.releaseAsync { }
        controller.releaseAsync { }
        assertNull(controller.currentHandler)
    }
}
