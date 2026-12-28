package com.aex.noctis

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.aex.noctis.domain.model.MediaUri
import com.aex.noctis.ui.editor.GalleryEditorScreen
import com.aex.noctis.ui.editor.GalleryEditorViewModel
import com.aex.noctis.ui.editor.components.GalleryCircleRevealHost
import com.aex.noctis.ui.theme.NoctisTheme

/**
 * Dedicated translucent-window Activity for Noctis Gallery Preview Carousel & Re-Preset Studio.
 * Uses shared-coordinate circular reveal (`GalleryCircleRevealHost`) from/to the Camera's `54.dp`
 * bottom-left preview circle so opening and EVERY back/dismiss mechanism share the exact same arc.
 */
class GalleryActivity : ComponentActivity() {

    private var restoredSourceUri: String? = null

    private val editorViewModel: GalleryEditorViewModel by lazy {
        val container = (application as NoctisApplication).container
        val sourceUri = MediaUri(restoredSourceUri ?: intent.getStringExtra(EXTRA_SOURCE_URI).orEmpty())
        val initialThumbnail = container.consumeGallerySeed(sourceUri)
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                container.createGalleryEditorViewModel(
                    sourceUri = sourceUri,
                    initialThumbnail = initialThumbnail
                ) as T
        }
        ViewModelProvider(this, factory)[GalleryEditorViewModel::class.java]
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        disableSystemActivityTransitions()
        super.onCreate(savedInstanceState)
        restoredSourceUri = savedInstanceState?.getString(STATE_ACTIVE_URI)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        window.isNavigationBarContrastEnforced = false
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }

        val container = (application as NoctisApplication).container
        val originBoundsPx = container.readGalleryThumbBounds()
        val viewModel = editorViewModel

        setContent {
            NoctisTheme {
                GalleryCircleRevealHost(
                    originBoundsPx = originBoundsPx,
                    onFinishActivity = { finishWithoutSystemTransition() }
                ) { chromeRevealAlpha, isExiting, onRequestExit ->
                    GalleryEditorScreen(
                        viewModel = viewModel,
                        chromeRevealAlpha = chromeRevealAlpha,
                        isActivityExiting = isExiting,
                        onOpenPhotoEditor = { uri, bitmap, isFullPreview ->
                            container.seedEditorPreviewSeed(uri, bitmap, isFullPreview)
                            EditorActivity.createIntent(this, uri)
                        },
                        onNavigateBack = onRequestExit
                    )
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val activeUri = editorViewModel.uiState.value.sourceUri.value
        if (activeUri.isNotBlank()) {
            outState.putString(STATE_ACTIVE_URI, activeUri)
        }
    }

    private fun disableSystemActivityTransitions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    private fun finishWithoutSystemTransition() {
        finish()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    companion object {
        private const val EXTRA_SOURCE_URI = "com.aex.noctis.EXTRA_SOURCE_URI"
        private const val STATE_ACTIVE_URI = "com.aex.noctis.STATE_ACTIVE_URI"

        fun createIntent(context: Context, sourceUri: MediaUri): Intent =
            Intent(context, GalleryActivity::class.java).apply {
                putExtra(EXTRA_SOURCE_URI, sourceUri.value)
            }
    }
}
