package com.aex.noctis

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.aex.noctis.ui.camera.CameraViewModel
import com.aex.noctis.ui.navigation.NoctisNavHost
import com.aex.noctis.ui.theme.NoctisTheme

class MainActivity : ComponentActivity() {

    @Volatile
    private var isCameraRouteActive: Boolean = true
    private val consumedVolumeKeys = mutableSetOf<Int>()

    private val cameraViewModel: CameraViewModel by lazy {
        val container = (application as NoctisApplication).container
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                container.createCameraViewModel() as T
        }
        ViewModelProvider(this, factory)[CameraViewModel::class.java]
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        val container = (application as NoctisApplication).container

        setContent {
            NoctisTheme {
                NoctisNavHost(
                    container = container,
                    cameraViewModel = cameraViewModel,
                    onCameraRouteActiveChange = { active -> isCameraRouteActive = active }
                )
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if ((keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) &&
            isCameraRouteActive &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
            cameraViewModel.canHandleVolumeShutter()
        ) {
            consumedVolumeKeys.add(keyCode)
            if (event?.repeatCount == 0) {
                val hasAudio = ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                cameraViewModel.onVolumeShutterPressed(hasAudioPermission = hasAudio)
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (consumedVolumeKeys.remove(keyCode)) {
            return true
        }
        return super.onKeyUp(keyCode, event)
    }
}
