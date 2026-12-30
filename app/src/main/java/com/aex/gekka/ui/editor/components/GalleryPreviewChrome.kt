package com.aex.gekka.ui.editor.components

import android.graphics.Bitmap
import android.text.format.DateFormat
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesomeMotion
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.aex.gekka.R
import com.aex.gekka.domain.model.GalleryPhotoItem
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaDimens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull

private val FILMSTRIP_ITEM_SHAPE = RoundedCornerShape(4.dp)

/**
 * Samsung One UI 7 × Leica FOTOS Gallery Preview Header:
 * - Left: ripple-free `←` Back + crisp left-aligned capture date/time & subtle `1 / N` count.
 * - Right: ripple-free Gallery Picker icon to open any Samsung Gallery photo.
 */
@Composable
fun GalleryPreviewTopBar(
    activePhoto: GalleryPhotoItem?,
    currentIndex: Int,
    totalCount: Int,
    onBack: () -> Unit,
    onOpenCollage: () -> Unit,
    onOpenBatch: () -> Unit,
    onPickOtherPhoto: () -> Unit,
    modifier: Modifier = Modifier
) {
    val locale = LocalLocale.current.platformLocale
    val dateTimeLabel = remember(activePhoto?.dateTakenMs, locale) {
        activePhoto?.dateTakenMs?.takeIf { it > 0L }?.let { formatCompactTimestamp(it, locale) }.orEmpty()
    }
    val topVeil = remember {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to GekkaColors.BackgroundPure.copy(alpha = 0.76f),
                0.70f to GekkaColors.BackgroundPure.copy(alpha = 0.30f),
                1.0f to Color.Transparent
            )
        )
    }
    val textShadow = remember {
        Shadow(color = Color.Black.copy(alpha = 0.85f), offset = Offset(0f, 1f), blurRadius = 6f)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(topVeil)
            .statusBarsPadding()
            .displayCutoutPadding()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PreviewIconAction(
            icon = Icons.AutoMirrored.Outlined.ArrowBack,
            contentDescription = stringResource(R.string.cd_back),
            onClick = onBack
        )

        Spacer(modifier = Modifier.width(4.dp))

        Column(modifier = Modifier.weight(1f)) {
            if (dateTimeLabel.isNotEmpty()) {
                Text(
                    text = dateTimeLabel,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                        shadow = textShadow
                    ),
                    color = GekkaColors.TextPrimary
                )
            }
            if (totalCount > 1) {
                val positionCd = stringResource(R.string.cd_gallery_position, currentIndex + 1, totalCount)
                Text(
                    text = "${currentIndex + 1} / $totalCount",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 11.sp,
                        fontFeatureSettings = "tnum",
                        shadow = textShadow
                    ),
                    color = GekkaColors.TextPrimary.copy(alpha = 0.65f),
                    modifier = Modifier.semantics { contentDescription = positionCd }
                )
            }
        }

        var studioMenuExpanded by remember { mutableStateOf(false) }
        Box {
            PreviewIconAction(
                icon = Icons.Rounded.Add,
                contentDescription = stringResource(R.string.cd_gallery_more_actions),
                onClick = { studioMenuExpanded = true }
            )

            DropdownMenu(
                expanded = studioMenuExpanded,
                onDismissRequest = { studioMenuExpanded = false },
                containerColor = Color(0xFF141417),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.12f))
            ) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(R.string.gallery_menu_pick_photo),
                            style = MaterialTheme.typography.bodyMedium,
                            color = GekkaColors.TextPrimary
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.PhotoLibrary,
                            contentDescription = null,
                            tint = GekkaColors.TextPrimary.copy(alpha = 0.86f),
                            modifier = Modifier.size(19.dp)
                        )
                    },
                    onClick = {
                        studioMenuExpanded = false
                        onPickOtherPhoto()
                    }
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(R.string.cd_open_collage),
                            style = MaterialTheme.typography.bodyMedium,
                            color = GekkaColors.TextPrimary
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.DashboardCustomize,
                            contentDescription = null,
                            tint = GekkaColors.TextPrimary.copy(alpha = 0.86f),
                            modifier = Modifier.size(19.dp)
                        )
                    },
                    onClick = {
                        studioMenuExpanded = false
                        onOpenCollage()
                    }
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(R.string.batch_title),
                            style = MaterialTheme.typography.bodyMedium,
                            color = GekkaColors.TextPrimary
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesomeMotion,
                            contentDescription = null,
                            tint = GekkaColors.TextPrimary.copy(alpha = 0.86f),
                            modifier = Modifier.size(19.dp)
                        )
                    },
                    onClick = {
                        studioMenuExpanded = false
                        onOpenBatch()
                    }
                )
            }
        }
    }
}

/**
 * Samsung One UI 7 × Leica FOTOS Bottom Strip:
 * - Center-anchored parted-gap thumbnail filmstrip (`6dp` animated breathing gap around active shot).
 * - Symmetrical 4-icon thumb-zone bar: `Share` · `Edit` (Warm Amber) · `Info` · `Delete`.
 */
@Composable
fun GalleryPreviewBottomBar(
    photos: List<GalleryPhotoItem>,
    currentIndex: Int,
    thumbnailBitmaps: Map<String, Bitmap>,
    hasActiveItem: Boolean,
    canEdit: Boolean,
    canDelete: Boolean,
    onRequestThumbnail: (MediaUri) -> Unit,
    onSelectIndex: (Int) -> Unit,
    onScrubToIndex: (Int) -> Unit,
    onShare: () -> Unit,
    onEnterEditMode: () -> Unit,
    onShowInfo: () -> Unit,
    onRequestDelete: () -> Unit,
    modifier: Modifier = Modifier,
    isVideo: Boolean = false
) {
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = currentIndex.coerceAtLeast(0)
    )
    val snapFling = rememberSnapFlingBehavior(
        lazyListState = listState,
        snapPosition = SnapPosition.Center
    )
    val isDragged by listState.interactionSource.collectIsDraggedAsState()
    var isUserScrubbing by remember { mutableStateOf(false) }
    val latestCurrentIndex by rememberUpdatedState(currentIndex)
    val latestOnScrub by rememberUpdatedState(onScrubToIndex)
    var lastScrubbedIndex by remember { mutableIntStateOf(-1) }
    val bottomVeil = remember {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to Color.Transparent,
                0.28f to GekkaColors.BackgroundPure.copy(alpha = 0.62f),
                1.0f to GekkaColors.BackgroundPure.copy(alpha = 0.92f)
            )
        )
    }

    // Track true user drag + momentum fling/snap separately from programmatic animateScrollToItem
    LaunchedEffect(isDragged, listState.isScrollInProgress) {
        if (isDragged) {
            isUserScrubbing = true
        } else if (!listState.isScrollInProgress) {
            isUserScrubbing = false
        }
    }

    // Live bi-directional center-snap scrubbing ONLY during user drag/fling (never programmatic scroll)
    LaunchedEffect(listState, photos.size) {
        if (photos.size <= 1) return@LaunchedEffect
        snapshotFlow {
            if ((!isDragged && !isUserScrubbing) || !listState.isScrollInProgress) return@snapshotFlow null
            val info = listState.layoutInfo
            val visible = info.visibleItemsInfo
            if (visible.isEmpty()) return@snapshotFlow null
            val centerOffset = (info.viewportSize.width / 2) - info.beforeContentPadding
            visible.minByOrNull { item ->
                abs((item.offset + item.size / 2) - centerOffset)
            }?.index
        }
            .filterNotNull()
            .distinctUntilChanged()
            .collect { centeredIdx ->
                if (centeredIdx in photos.indices && centeredIdx != latestCurrentIndex) {
                    lastScrubbedIndex = centeredIdx
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    latestOnScrub(centeredIdx)
                }
            }
    }

    // Smoothly center filmstrip on tap or external pager swipe (never fighting user drag/snapFling)
    LaunchedEffect(currentIndex, photos.size) {
        if (currentIndex == lastScrubbedIndex) {
            lastScrubbedIndex = -1
            return@LaunchedEffect
        }
        if (!isDragged && !isUserScrubbing && photos.isNotEmpty() && currentIndex in photos.indices) {
            listState.animateScrollToItem(index = currentIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(bottomVeil)
            .navigationBarsPadding()
            .padding(top = 18.dp, bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (photos.size > 1) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                // Fixed 32.dp layout slots guarantee 0px LazyRow re-layout jitter while scrubbing
                val edgePad = ((maxWidth - 32.dp) / 2).coerceAtLeast(16.dp)
                LazyRow(
                    state = listState,
                    flingBehavior = snapFling,
                    contentPadding = PaddingValues(horizontal = edgePad),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(
                        items = photos,
                        key = { _, item -> item.uri.value }
                    ) { index, item ->
                        LaunchedEffect(item.uri.value) {
                            onRequestThumbnail(item.uri)
                        }
                        PartedFilmstripItem(
                            bitmap = thumbnailBitmaps[item.uri.value],
                            isVideo = item.isVideo,
                            selected = index == currentIndex,
                            relativeSide = when {
                                index < currentIndex -> -1
                                index > currentIndex -> 1
                                else -> 0
                            },
                            onClick = {
                                if (index != currentIndex) {
                                    isUserScrubbing = false
                                    lastScrubbedIndex = -1
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectIndex(index)
                                }
                            }
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        // Minimalist 4-Icon Action Bar (One UI 7 / Apple Photos symmetry)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            PreviewIconAction(
                icon = Icons.Outlined.Share,
                contentDescription = stringResource(
                    if (isVideo) R.string.cd_share_video else R.string.cd_share_photo
                ),
                enabled = hasActiveItem,
                onClick = onShare
            )
            PreviewIconAction(
                icon = Icons.Outlined.Edit,
                contentDescription = stringResource(R.string.action_edit),
                enabled = canEdit,
                onClick = onEnterEditMode
            )
            PreviewIconAction(
                icon = Icons.Outlined.Info,
                contentDescription = stringResource(
                    if (isVideo) R.string.cd_video_info else R.string.cd_photo_info
                ),
                enabled = hasActiveItem,
                onClick = onShowInfo
            )
            PreviewIconAction(
                icon = Icons.Outlined.DeleteOutline,
                contentDescription = stringResource(
                    if (isVideo) R.string.cd_delete_video else R.string.cd_delete_photo
                ),
                enabled = canDelete,
                onClick = onRequestDelete
            )
        }
    }
}

@Composable
private fun PartedFilmstripItem(
    bitmap: Bitmap?,
    isVideo: Boolean,
    selected: Boolean,
    relativeSide: Int,
    onClick: () -> Unit
) {
    val density = LocalDensity.current
    val partShiftPx = with(density) { 8.dp.toPx() }
    val scaleX by animateFloatAsState(
        targetValue = if (selected) 1.32f else 1f,
        animationSpec = spring(dampingRatio = 0.86f, stiffness = 620f),
        label = "filmstrip_sx"
    )
    val scaleY by animateFloatAsState(
        targetValue = if (selected) 1.20f else 1f,
        animationSpec = spring(dampingRatio = 0.86f, stiffness = 620f),
        label = "filmstrip_sy"
    )
    val shiftX by animateFloatAsState(
        targetValue = relativeSide * partShiftPx,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 620f),
        label = "filmstrip_part_x"
    )
    val itemAlpha by animateFloatAsState(
        targetValue = if (selected) 1f else 0.58f,
        animationSpec = tween(140),
        label = "filmstrip_alpha"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) GekkaColors.AccentAmber else Color.Transparent,
        animationSpec = tween(140),
        label = "filmstrip_border"
    )

    // Fixed 32x52dp layout box so LazyRow NEVER re-measures widths mid-scroll (120Hz glide)
    Box(
        modifier = Modifier
            .size(width = 32.dp, height = 52.dp)
            .zIndex(if (selected) 2f else 0f)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.RadioButton,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = 28.dp, height = 40.dp)
                .graphicsLayer {
                    this.scaleX = scaleX
                    this.scaleY = scaleY
                    translationX = shiftX
                    alpha = itemAlpha
                }
                .clip(FILMSTRIP_ITEM_SHAPE)
                .background(Color.White.copy(alpha = 0.08f))
                .border(if (selected) 1.dp else 0.dp, borderColor, FILMSTRIP_ITEM_SHAPE)
        ) {
            if (bitmap != null) {
                val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
                Image(
                    bitmap = imageBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (isVideo) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(2.dp)
                        .background(Color.Black.copy(alpha = 0.56f), RoundedCornerShape(3.dp))
                        .padding(1.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.94f),
                        modifier = Modifier.size(10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewIconAction(
    icon: ImageVector,
    contentDescription: String,
    tint: Color = GekkaColors.TextPrimary.copy(alpha = 0.90f),
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.85f else 1f,
        animationSpec = spring(dampingRatio = 0.64f, stiffness = 560f),
        label = "preview_icon_scale"
    )

    Box(
        modifier = Modifier
            .size(GekkaDimens.MinTouchTarget)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.28f
            }
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
    }
}

private fun formatCompactTimestamp(epochMs: Long, locale: Locale): String {
    val pattern = DateFormat.getBestDateTimePattern(locale, "dd MMM HH:mm")
    return SimpleDateFormat(pattern, locale).format(Date(epochMs))
}
