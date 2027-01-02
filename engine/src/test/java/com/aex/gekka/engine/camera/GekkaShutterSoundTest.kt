package com.aex.gekka.engine.camera

import android.content.Context
import android.media.AudioManager
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GekkaShutterSoundTest {

    @Test
    fun `playShutterClick and concurrent release do not throw under Robolectric AudioManager`() {
        val context: Context = RuntimeEnvironment.getApplication()
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL

        val sound = GekkaShutterSound(context)
        repeat(5) {
            sound.playShutterClick()
        }
        sound.playVideoStart()
        sound.playVideoStop()
        sound.release()
        sound.playShutterClick()
    }
}
