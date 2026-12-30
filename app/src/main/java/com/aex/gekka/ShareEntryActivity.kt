package com.aex.gekka

import android.content.ClipData
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesomeMotion
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.ShareIntentRoute
import com.aex.gekka.domain.model.ShareIntentRoutingPolicy
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaTheme

/**
 * Lightweight exported entry router for external Share/Edit intents (`ACTION_SEND`, `ACTION_EDIT`,
 * `ACTION_SEND_MULTIPLE`) and Home Screen App Shortcuts (`Edit Foto`, `Edit Banyak`, `Kolase`).
 *
 * Uses zero storage permissions — strictly propagates `FLAG_GRANT_READ_URI_PERMISSION` + `ClipData`
 * to Gekka's internal `EditorActivity`, `CollageActivity`, or `BatchEditActivity`.
 */
class ShareEntryActivity : ComponentActivity() {

    private val pickSingleForEditor = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val target = EditorActivity.createIntent(
                context = this,
                sourceUri = MediaUri(uri.toString()),
                fromExternalShare = true
            ).withGrantedUris(listOf(uri))
            startActivity(target)
        }
        finish()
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

        when (intent?.action) {
            ACTION_SHORTCUT_PICK_EDIT -> {
                pickSingleForEditor.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
                return
            }

            ACTION_SHORTCUT_BATCH -> {
                startActivity(BatchEditActivity.createIntent(this, fromExternalShare = true))
                finish()
                return
            }

            ACTION_SHORTCUT_COLLAGE -> {
                startActivity(CollageActivity.createIntent(this, initialUris = emptyList(), fromExternalShare = true))
                finish()
                return
            }
        }

        val incomingUris = extractIncomingUris(intent)
        when (val route = ShareIntentRoutingPolicy.resolve(incomingUris.map { MediaUri(it.toString()) })) {
            ShareIntentRoute.None -> finish()

            is ShareIntentRoute.SingleEditor -> {
                val target = EditorActivity.createIntent(
                    context = this,
                    sourceUri = route.uri,
                    fromExternalShare = true
                ).withGrantedUris(listOf(route.uri.value.toUri()))
                startActivity(target)
                finish()
            }

            is ShareIntentRoute.BatchStudio -> {
                val target = BatchEditActivity.createIntent(
                    context = this,
                    initialUris = route.uris,
                    fromExternalShare = true,
                    truncatedCount = route.truncatedCount
                ).withGrantedUris(route.uris.map { it.value.toUri() })
                startActivity(target)
                finish()
            }

            is ShareIntentRoute.ChooseCollageOrBatch -> {
                setContent {
                    GekkaTheme {
                        ShareMultiChoiceSheet(
                            photoCount = route.uris.size,
                            onChooseCollage = {
                                val target = CollageActivity.createIntent(
                                    context = this,
                                    initialUris = route.uris,
                                    fromExternalShare = true
                                ).withGrantedUris(route.uris.map { it.value.toUri() })
                                startActivity(target)
                                finish()
                            },
                            onChooseBatch = {
                                val target = BatchEditActivity.createIntent(
                                    context = this,
                                    initialUris = route.uris,
                                    fromExternalShare = true
                                ).withGrantedUris(route.uris.map { it.value.toUri() })
                                startActivity(target)
                                finish()
                            },
                            onDismiss = { finish() }
                        )
                    }
                }
            }
        }
    }

    private fun extractIncomingUris(src: Intent?): List<Uri> {
        if (src == null) return emptyList()
        val result = linkedSetOf<Uri>()
        when (src.action) {
            Intent.ACTION_EDIT -> {
                src.data?.let(result::add)
                getParcelableUri(src, Intent.EXTRA_STREAM)?.let(result::add)
            }

            Intent.ACTION_SEND -> {
                getParcelableUri(src, Intent.EXTRA_STREAM)?.let(result::add)
                src.data?.let(result::add)
            }

            Intent.ACTION_SEND_MULTIPLE -> {
                getParcelableUriList(src, Intent.EXTRA_STREAM).forEach(result::add)
            }
        }
        src.clipData?.let { clip ->
            for (i in 0 until clip.itemCount) {
                clip.getItemAt(i)?.uri?.let(result::add)
            }
        }
        return result.toList()
    }

    private fun getParcelableUri(src: Intent, key: String): Uri? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            src.getParcelableExtra(key, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            src.getParcelableExtra(key)
        }

    private fun getParcelableUriList(src: Intent, key: String): List<Uri> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            src.getParcelableArrayListExtra(key, Uri::class.java).orEmpty()
        } else {
            @Suppress("DEPRECATION")
            src.getParcelableArrayListExtra<Uri>(key).orEmpty()
        }

    private fun Intent.withGrantedUris(uris: List<Uri>): Intent = apply {
        if (uris.isEmpty()) return@apply
        val clip = ClipData.newRawUri("gekka_shared", uris.first())
        for (i in 1 until uris.size) {
            clip.addItem(ClipData.Item(uris[i]))
        }
        clipData = clip
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    companion object {
        const val ACTION_SHORTCUT_PICK_EDIT = "com.aex.gekka.action.SHORTCUT_PICK_EDIT"
        const val ACTION_SHORTCUT_BATCH = "com.aex.gekka.action.SHORTCUT_BATCH"
        const val ACTION_SHORTCUT_COLLAGE = "com.aex.gekka.action.SHORTCUT_COLLAGE"
    }
}

@Composable
private fun ShareMultiChoiceSheet(
    photoCount: Int,
    onChooseCollage: () -> Unit,
    onChooseBatch: () -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ComposeColor.Black.copy(alpha = 0.72f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(GekkaColors.SurfaceElevated)
                .border(0.75.dp, ComposeColor.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                .clickable(enabled = false, onClick = {})
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = pluralStringResource(R.plurals.share_chooser_title, photoCount, photoCount),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = GekkaColors.TextPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.share_chooser_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = GekkaColors.TextSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(GekkaColors.AccentAmber)
                        .clickable(role = Role.Button, onClick = onChooseCollage)
                        .padding(vertical = 13.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DashboardCustomize,
                        contentDescription = null,
                        tint = ComposeColor.Black,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.share_action_collage),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = ComposeColor.Black
                    )
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ComposeColor.White.copy(alpha = 0.10f))
                        .clickable(role = Role.Button, onClick = onChooseBatch)
                        .padding(vertical = 13.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesomeMotion,
                        contentDescription = null,
                        tint = GekkaColors.TextPrimary,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.share_action_batch),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = GekkaColors.TextPrimary
                    )
                }
            }
        }
    }
}
