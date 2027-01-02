package com.aex.gekka

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Color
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.aex.gekka.di.GalleryTransitionCache
import com.aex.gekka.domain.model.GekkaConstants
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.ui.editor.GalleryEditorViewModel
import com.aex.gekka.ui.editor.PhotoEditorScreen
import com.aex.gekka.ui.theme.ExternalSaveCompleteOverlay
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaEditorialDialog
import com.aex.gekka.ui.theme.GekkaTheme
import dagger.hilt.android.AndroidEntryPoint
import timber.log.Timber
import dagger.hilt.android.lifecycle.withCreationCallback
import javax.inject.Inject

/**
 * Dedicated full-screen opaque AMOLED `#000000` Activity for Gekka Photo Re-Preset Studio.
 * Supports both in-app Gallery launch (returns `RESULT_OK` URI) and external Share / Shortcut
 * launch (displays post-save `Bagikan` / `Selesai` overlay).
 */
@AndroidEntryPoint
class EditorActivity : ComponentActivity() {

    @Inject
    lateinit var transitionCache: GalleryTransitionCache

    private lateinit var fromExternalShareState: androidx.compose.runtime.MutableState<Boolean>
    private lateinit var externalSavedUriState: androidx.compose.runtime.MutableState<MediaUri?>
    private val pendingReplacePhotoState = mutableStateOf<Pair<MediaUri, Boolean>?>(null)

    private val editorViewModel: GalleryEditorViewModel by viewModels(
        extrasProducer = {
            val rawUri = intent.getStringExtra(EXTRA_SOURCE_URI).orEmpty()
            val validUriStr = rawUri.takeIf { isContentUriString(it) }.orEmpty()
            val sourceUri = MediaUri(validUriStr)
            val seeded = transitionCache.consumeEditorPreviewSeed(sourceUri)
            defaultViewModelCreationExtras.withCreationCallback<GalleryEditorViewModel.Factory> { factory ->
                factory.create(
                    sourceUri = sourceUri.value,
                    initialThumbnail = seeded?.first,
                    startInEditMode = true,
                    initialSeedIsFullPreview = seeded?.second == true
                )
            }
        }
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        window.isNavigationBarContrastEnforced = false
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }

        val initialFromExternal = savedInstanceState?.getBoolean(
            STATE_FROM_EXTERNAL_SHARE,
            intent.getBooleanExtra(EXTRA_FROM_EXTERNAL_SHARE, false)
        ) ?: intent.getBooleanExtra(EXTRA_FROM_EXTERNAL_SHARE, false)
        fromExternalShareState = mutableStateOf(initialFromExternal)
        externalSavedUriState = mutableStateOf(
            savedInstanceState?.getString(STATE_EXTERNAL_SAVED_URI)?.takeIf { it.isNotBlank() }?.let(::MediaUri)
        )
        val viewModel = editorViewModel

        setContent {
            GekkaTheme {
                val externalSavedUri = externalSavedUriState.value
                val fromExternal = fromExternalShareState.value
                Box(modifier = Modifier.fillMaxSize()) {
                    PhotoEditorScreen(
                        viewModel = viewModel,
                        onPhotoExported = { exportedUri ->
                            if (fromExternal) {
                                externalSavedUriState.value = exportedUri
                            } else {
                                val data = Intent().putExtra(EXTRA_EXPORTED_URI, exportedUri.value)
                                setResult(Activity.RESULT_OK, data)
                                finish()
                            }
                        },
                        onCloseEditor = { finish() }
                    )

                    externalSavedUri?.let { saved ->
                        ExternalSaveCompleteOverlay(
                            onShare = { shareSingleImage(saved) },
                            onDone = { finish() }
                        )
                    }

                    pendingReplacePhotoState.value?.let { (incomingUri, incomingExternal) ->
                        GekkaEditorialDialog(
                            title = stringResource(R.string.editor_discard_title),
                            confirmLabel = stringResource(R.string.action_discard),
                            destructive = true,
                            onConfirm = {
                                pendingReplacePhotoState.value = null
                                applyIncomingPhoto(incomingUri, incomingExternal)
                            },
                            onDismiss = { pendingReplacePhotoState.value = null }
                        ) {
                            Text(
                                text = stringResource(R.string.editor_discard_body),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp
                                ),
                                color = GekkaColors.TextSecondary
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::fromExternalShareState.isInitialized) {
            outState.putBoolean(STATE_FROM_EXTERNAL_SHARE, fromExternalShareState.value)
        }
        if (::externalSavedUriState.isInitialized) {
            externalSavedUriState.value?.let { outState.putString(STATE_EXTERNAL_SAVED_URI, it.value) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val newUriStr = intent.getStringExtra(EXTRA_SOURCE_URI)
        if (!newUriStr.isNullOrBlank() && isContentUriString(newUriStr)) {
            val incomingUri = MediaUri(newUriStr)
            val incomingExternal = intent.getBooleanExtra(EXTRA_FROM_EXTERNAL_SHARE, false)
            if (editorViewModel.uiState.value.hasAppliedEdit &&
                editorViewModel.uiState.value.sourceUri != incomingUri
            ) {
                pendingReplacePhotoState.value = incomingUri to incomingExternal
            } else {
                applyIncomingPhoto(incomingUri, incomingExternal)
            }
        }
    }

    private fun applyIncomingPhoto(uri: MediaUri, fromExternal: Boolean) {
        if (::fromExternalShareState.isInitialized) {
            fromExternalShareState.value = fromExternal
        }
        if (::externalSavedUriState.isInitialized) {
            externalSavedUriState.value = null
        }
        editorViewModel.loadNewSourcePhoto(uri)
    }

    private fun shareSingleImage(mediaUri: MediaUri) {
        val uri = mediaUri.value.toUri()
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = GekkaConstants.Storage.MIME_JPEG
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri("", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(Intent.createChooser(shareIntent, null))
        } catch (e: ActivityNotFoundException) {
            Timber.w(e, "Failed to launch share chooser for image")
            Toast.makeText(this, R.string.editor_share_failed, Toast.LENGTH_SHORT).show()
        } catch (e: SecurityException) {
            Timber.w(e, "Permission denied launching share chooser for image")
            Toast.makeText(this, R.string.editor_share_failed, Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        private const val EXTRA_SOURCE_URI = "com.aex.gekka.EXTRA_EDITOR_SOURCE_URI"
        private const val EXTRA_FROM_EXTERNAL_SHARE = "com.aex.gekka.EXTRA_EDITOR_FROM_EXTERNAL"
        private const val STATE_FROM_EXTERNAL_SHARE = "com.aex.gekka.STATE_EDITOR_FROM_EXTERNAL"
        private const val STATE_EXTERNAL_SAVED_URI = "com.aex.gekka.STATE_EDITOR_EXTERNAL_SAVED_URI"
        const val EXTRA_EXPORTED_URI = "com.aex.gekka.EXTRA_EDITOR_EXPORTED_URI"

        private fun isContentUriString(value: String): Boolean {
            val parsed = runCatching { value.toUri() }.getOrNull() ?: return false
            return parsed.scheme.equals("content", ignoreCase = true)
        }

        fun createIntent(
            context: Context,
            sourceUri: MediaUri,
            fromExternalShare: Boolean = false
        ): Intent = Intent(context, EditorActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(EXTRA_SOURCE_URI, sourceUri.value)
            putExtra(EXTRA_FROM_EXTERNAL_SHARE, fromExternalShare)
            val parsed = runCatching { sourceUri.value.toUri() }.getOrNull()
            if (parsed != null && parsed.scheme.equals("content", ignoreCase = true)) {
                clipData = ClipData.newRawUri("gekka_edit", parsed)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }
}
