package com.aex.noctis

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.aex.noctis.ui.camera.CameraViewModel
import com.aex.noctis.ui.navigation.NoctisNavHost
import com.aex.noctis.ui.theme.NoctisTheme

class MainActivity : ComponentActivity() {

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
                    cameraViewModel = cameraViewModel
                )
            }
        }
    }
}
