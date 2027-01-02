package com.aex.gekka

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.net.toUri
import com.aex.gekka.di.GalleryTransitionCache
import com.aex.gekka.domain.model.GekkaConstants
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.ui.editor.GalleryEditorScreen
import com.aex.gekka.ui.editor.GalleryEditorViewModel
import com.aex.gekka.ui.editor.components.GalleryCircleRevealHost
import com.aex.gekka.ui.theme.ExternalSaveCompleteOverlay
import com.aex.gekka.ui.theme.GekkaTheme
import dagger.hilt.android.AndroidEntryPoint
import timber.log.Timber
import dagger.hilt.android.lifecycle.withCreationCallback
import javax.inject.Inject

/**
 * Dedicated translucent-window Activity for Gekka Gallery Preview Carousel & Re-Preset Studio.
 * Uses shared-coordinate circular reveal (`GalleryCircleRevealHost`) from/to the Camera's `54.dp`
 * bottom-left preview circle so opening and EVERY back/dismiss mechanism share the exact same arc.
 */
@AndroidEntryPoint
class GalleryActivity : ComponentActivity() {

    @Inject
    lateinit var transitionCache: GalleryTransitionCache

    private var restoredSourceUri: String? = null

    private val editorViewModel: GalleryEditorViewModel by viewModels(
        extrasProducer = {
            val sourceUri = MediaUri(restoredSourceUri ?: intent.getStringExtra(EXTRA_SOURCE_URI).orEmpty())
            val initialThumbnail = transitionCache.consumeGallerySeed(sourceUri)
            defaultViewModelCreationExtras.withCreationCallback<GalleryEditorViewModel.Factory> { factory ->
                factory.create(
                    sourceUri = sourceUri.value,
                    initialThumbnail = initialThumbnail,
                    startInEditMode = false,
                    initialSeedIsFullPreview = false
                )
            }
        }
    )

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

        val fromExternalShare = intent.getBooleanExtra(EXTRA_FROM_EXTERNAL_SHARE, false)
        val originBoundsPx = if (fromExternalShare) null else transitionCache.readGalleryThumbBounds()
        val viewModel = editorViewModel

        setContent {
            GekkaTheme {
                var externalSavedVideoUriStr by rememberSaveable { mutableStateOf<String?>(null) }
                Box(modifier = Modifier.fillMaxSize()) {
                    GalleryCircleRevealHost(
                        originBoundsPx = originBoundsPx,
                        onFinishActivity = { finishWithoutSystemTransition() }
                    ) { chromeRevealAlpha, isExiting, onRequestExit ->
                        GalleryEditorScreen(
                            viewModel = viewModel,
                            chromeRevealAlpha = chromeRevealAlpha,
                            isActivityExiting = isExiting,
                            fromExternalShare = fromExternalShare,
                            onExternalVideoSaved = { saved -> externalSavedVideoUriStr = saved.value },
                            onOpenPhotoEditor = { uri, bitmap, isFullPreview ->
                                transitionCache.seedEditorPreviewSeed(uri, bitmap, isFullPreview)
                                EditorActivity.createIntent(this@GalleryActivity, uri)
                            },
                            onNavigateBack = onRequestExit
                        )
                    }

                    externalSavedVideoUriStr?.let { savedStr ->
                        val saved = MediaUri(savedStr)
                        ExternalSaveCompleteOverlay(
                            onShare = { shareSavedVideo(saved) },
                            onDone = { finishWithoutSystemTransition() }
                        )
                    }
                }
            }
        }
    }

    private fun shareSavedVideo(mediaUri: MediaUri) {
        val uri = mediaUri.value.toUri()
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = GekkaConstants.Storage.MIME_MP4
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri("", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(Intent.createChooser(shareIntent, null))
        } catch (e: ActivityNotFoundException) {
            Timber.w(e, "Failed to launch share chooser for video")
            Toast.makeText(this, R.string.editor_share_failed, Toast.LENGTH_SHORT).show()
        } catch (e: SecurityException) {
            Timber.w(e, "Permission denied launching share chooser for video")
            Toast.makeText(this, R.string.editor_share_failed, Toast.LENGTH_SHORT).show()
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
        private const val EXTRA_SOURCE_URI = "com.aex.gekka.EXTRA_SOURCE_URI"
        private const val EXTRA_FROM_EXTERNAL_SHARE = "com.aex.gekka.EXTRA_GALLERY_FROM_EXTERNAL"
        private const val STATE_ACTIVE_URI = "com.aex.gekka.STATE_ACTIVE_URI"

        fun createIntent(
            context: Context,
            sourceUri: MediaUri,
            fromExternalShare: Boolean = false
        ): Intent =
            Intent(context, GalleryActivity::class.java).apply {
                putExtra(EXTRA_SOURCE_URI, sourceUri.value)
                putExtra(EXTRA_FROM_EXTERNAL_SHARE, fromExternalShare)
                val parsed = runCatching { sourceUri.value.toUri() }.getOrNull()
                if (parsed != null && parsed.scheme == "content") {
                    clipData = ClipData.newRawUri("gekka_media", parsed)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
    }
}
