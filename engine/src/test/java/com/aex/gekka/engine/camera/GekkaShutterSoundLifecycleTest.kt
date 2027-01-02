package com.aex.gekka.engine.camera

import android.content.Context
import android.content.ContextWrapper
import org.junit.Test

class GekkaShutterSoundLifecycleTest {

    @Test
    fun `release is idempotent and post-release calls do not throw`() {
        val fakeContext = object : ContextWrapper(null) {
            override fun getApplicationContext(): Context = this
            override fun getSystemService(name: String): Any? = null
        }
        val sound = GekkaShutterSound(fakeContext)

        sound.release()
        sound.release()

        sound.playShutterClick()
        sound.playVideoStart()
        sound.playVideoStop()
    }
}
