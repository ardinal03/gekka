package com.aex.gekka

import android.Manifest
import android.content.ActivityNotFoundException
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
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.aex.gekka.di.GalleryTransitionCache
import com.aex.gekka.domain.model.CaptureMode
import com.aex.gekka.engine.shader.ViewfinderSurfaceBridge
import com.aex.gekka.ui.camera.CameraScreen
import com.aex.gekka.ui.camera.CameraViewModel
import com.aex.gekka.ui.settings.SettingsViewModel
import com.aex.gekka.ui.theme.GekkaTheme
import dagger.hilt.android.AndroidEntryPoint
import timber.log.Timber
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var viewfinderSurfaceBridge: ViewfinderSurfaceBridge

    @Inject
    lateinit var transitionCache: GalleryTransitionCache

    private val consumedVolumeKeys = mutableSetOf<Int>()
    private var isLaunchingGallery: Boolean = false

    private val cameraViewModel: CameraViewModel by viewModels()
    private val settingsViewModel: SettingsViewModel by viewModels()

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

        if (savedInstanceState == null) {
            applyShortcutIntentIfPresent(intent)
        }

        setContent {
            GekkaTheme {
                CameraScreen(
                    viewModel = cameraViewModel,
                    settingsViewModel = settingsViewModel,
                    createViewfinderSurface = viewfinderSurfaceBridge::createViewfinderSurface,
                    onGalleryThumbBoundsChanged = transitionCache::updateGalleryThumbBounds,
                    onOpenGalleryEditor = { mediaUri ->
                        if (!isLaunchingGallery) {
                            isLaunchingGallery = true
                            transitionCache.seedGalleryThumbnail(
                                uri = mediaUri,
                                bitmap = cameraViewModel.peekCachedThumbnail(mediaUri)
                            )
                            try {
                                startActivity(
                                    GalleryActivity.createIntent(this, mediaUri)
                                        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                )
                            } catch (e: ActivityNotFoundException) {
                                Timber.w(e, "Failed to launch GalleryActivity")
                                transitionCache.evictTransientBitmaps()
                                isLaunchingGallery = false
                            } catch (e: SecurityException) {
                                Timber.w(e, "Blocked from launching GalleryActivity")
                                transitionCache.evictTransientBitmaps()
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
        if (launchIntent?.action == ACTION_SHORTCUT_VIDEO &&
            !cameraViewModel.uiState.value.isRecordingVideo
        ) {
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
                cameraViewModel.requestVolumeShutter()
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
