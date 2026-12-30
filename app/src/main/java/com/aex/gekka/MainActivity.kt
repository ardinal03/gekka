package com.aex.gekka

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.aex.gekka.domain.model.CaptureMode
import com.aex.gekka.ui.camera.CameraScreen
import com.aex.gekka.ui.camera.CameraViewModel
import com.aex.gekka.ui.settings.SettingsViewModel
import com.aex.gekka.ui.theme.GekkaTheme

class MainActivity : ComponentActivity() {

    private val consumedVolumeKeys = mutableSetOf<Int>()
    private var isLaunchingGallery: Boolean = false

    private val cameraViewModel: CameraViewModel by lazy {
        val container = (application as GekkaApplication).container
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                container.createCameraViewModel() as T
        }
        ViewModelProvider(this, factory)[CameraViewModel::class.java]
    }

    private val settingsViewModel: SettingsViewModel by lazy {
        val container = (application as GekkaApplication).container
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                container.createSettingsViewModel() as T
        }
        ViewModelProvider(this, factory)[SettingsViewModel::class.java]
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        window.isNavigationBarContrastEnforced = false
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }

        val container = (application as GekkaApplication).container
        applyShortcutIntentIfPresent(intent)

        setContent {
            GekkaTheme {
                CameraScreen(
                    viewModel = cameraViewModel,
                    settingsViewModel = settingsViewModel,
                    createViewfinderSurface = container::createViewfinderSurface,
                    onGalleryThumbBoundsChanged = container::updateGalleryThumbBounds,
                    onOpenGalleryEditor = { mediaUri ->
                        if (!isLaunchingGallery) {
                            isLaunchingGallery = true
                            container.seedGalleryThumbnail(
                                uri = mediaUri,
                                bitmap = cameraViewModel.peekCachedThumbnail(mediaUri)
                            )
                            try {
                                startActivity(
                                    GalleryActivity.createIntent(this, mediaUri)
                                        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                )
                            } catch (_: Exception) {
                                isLaunchingGallery = false
                            }
                        }
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyShortcutIntentIfPresent(intent)
    }

    private fun applyShortcutIntentIfPresent(launchIntent: Intent?) {
        if (launchIntent?.action == ACTION_SHORTCUT_VIDEO) {
            cameraViewModel.setCaptureMode(CaptureMode.VIDEO)
        }
    }

    override fun onResume() {
        super.onResume()
        isLaunchingGallery = false
    }

    override fun onPause() {
        consumedVolumeKeys.clear()
        super.onPause()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (event?.isCanceled != true &&
            (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) &&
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

    companion object {
        const val ACTION_SHORTCUT_VIDEO = "com.aex.gekka.action.SHORTCUT_VIDEO"
    }
}
