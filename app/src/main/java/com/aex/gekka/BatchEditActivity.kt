package com.aex.gekka

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.aex.gekka.domain.model.GekkaConstants
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.ui.batch.BatchEditScreen
import com.aex.gekka.ui.batch.BatchEditViewModel
import com.aex.gekka.ui.theme.GekkaTheme

/**
 * Dedicated opaque AMOLED `#000000` Activity for Gekka's Batch Preset Studio (`v3.6-C`).
 * Reachable from Gallery header, Android App Shortcut (`Edit Banyak`), or external Share intents.
 */
class BatchEditActivity : ComponentActivity() {

    private val batchViewModel: BatchEditViewModel by lazy {
        val container = (application as GekkaApplication).container
        val initialUris = intent.getStringArrayListExtra(EXTRA_INITIAL_URIS)
            .orEmpty()
            .filter { it.isNotBlank() }
            .map(::MediaUri)
        val truncatedCount = intent.getIntExtra(EXTRA_TRUNCATED_COUNT, 0)
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                container.createBatchEditViewModel(
                    initialUris = initialUris,
                    initialTruncatedCount = truncatedCount
                ) as T
        }
        ViewModelProvider(this, factory)[BatchEditViewModel::class.java]
    }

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

        val fromExternal = intent.getBooleanExtra(EXTRA_FROM_EXTERNAL_SHARE, false)
        val viewModel = batchViewModel

        setContent {
            GekkaTheme {
                BatchEditScreen(
                    viewModel = viewModel,
                    onShareAllSaved = { savedUris ->
                        launchShareMultiple(savedUris)
                    },
                    onOpenGallerySaved = { firstSaved ->
                        if (fromExternal || callingActivity == null) {
                            startActivity(GalleryActivity.createIntent(this, firstSaved))
                            finish()
                        } else {
                            val data = Intent().putExtra(EXTRA_EXPORTED_URI, firstSaved.value)
                            setResult(Activity.RESULT_OK, data)
                            finish()
                        }
                    },
                    onClose = { finish() }
                )
            }
        }
    }

    private fun launchShareMultiple(savedUris: List<MediaUri>) {
        if (savedUris.isEmpty()) return
        val androidUris = ArrayList<Uri>(savedUris.size).apply {
            savedUris.forEach { add(it.value.toUri()) }
        }
        val shareIntent = if (androidUris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = GekkaConstants.Storage.MIME_JPEG
                putExtra(Intent.EXTRA_STREAM, androidUris.first())
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = GekkaConstants.Storage.MIME_JPEG
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, androidUris)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        try {
            startActivity(Intent.createChooser(shareIntent, null))
        } catch (_: Exception) {
            // No share target available
        }
    }

    companion object {
        private const val EXTRA_INITIAL_URIS = "com.aex.gekka.EXTRA_BATCH_INITIAL_URIS"
        private const val EXTRA_TRUNCATED_COUNT = "com.aex.gekka.EXTRA_BATCH_TRUNCATED_COUNT"
        private const val EXTRA_FROM_EXTERNAL_SHARE = "com.aex.gekka.EXTRA_BATCH_FROM_EXTERNAL"
        const val EXTRA_EXPORTED_URI = "com.aex.gekka.EXTRA_BATCH_EXPORTED_URI"

        fun createIntent(
            context: Context,
            initialUris: List<MediaUri> = emptyList(),
            fromExternalShare: Boolean = false,
            truncatedCount: Int = 0
        ): Intent = Intent(context, BatchEditActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (initialUris.isNotEmpty()) {
                putStringArrayListExtra(
                    EXTRA_INITIAL_URIS,
                    ArrayList(initialUris.map { it.value })
                )
            }
            putExtra(EXTRA_FROM_EXTERNAL_SHARE, fromExternalShare)
            if (truncatedCount > 0) {
                putExtra(EXTRA_TRUNCATED_COUNT, truncatedCount)
            }
        }
    }
}
