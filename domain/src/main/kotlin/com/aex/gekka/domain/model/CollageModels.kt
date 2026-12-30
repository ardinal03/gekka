package com.aex.gekka.domain.model

/**
 * Curated editorial Diptych & Triptych layouts for Gekka's Collage Studio.
 */
enum class CollageLayoutType(val slotCount: Int) {
    DIPTYCH_SIDE(2),
    DIPTYCH_STACK(2),
    TRIPTYCH_STRIP(3),
    EDITORIAL_HERO_THREE(3)
}

/**
 * Social & editorial canvas proportions for Collage export and preview.
 */
enum class CollageAspectRatio(val widthWeight: Int, val heightWeight: Int) {
    FEED_4_5(4, 5),
    SQUARE_1_1(1, 1),
    STORY_9_16(9, 16)
}

/**
 * Curated editorial paper stock backgrounds matching Gekka's Signature Frame palette.
 */
enum class CollagePaperStyle(val bgArgb: Long, val textArgb: Long, val rimArgb: Long) {
    WHITE(
        bgArgb = GekkaPalette.FRAME_BG_WHITE,
        textArgb = GekkaPalette.FRAME_PRIMARY_LIGHT_BG,
        rimArgb = 0x18000000L
    ),
    CREAM(
        bgArgb = GekkaPalette.FRAME_BG_POLAROID,
        textArgb = GekkaPalette.FRAME_POLAROID_TEXT,
        rimArgb = 0x1C000000L
    ),
    MATTE_BLACK(
        bgArgb = GekkaPalette.FRAME_BG_MATTE_BLACK,
        textArgb = GekkaPalette.FRAME_PRIMARY_DARK_BG,
        rimArgb = 0x24FFFFFFL
    )
}

/**
 * Border & inter-frame spacing density.
 */
enum class CollageSpacing(val marginRatio: Float, val gapRatio: Float) {
    TIGHT(marginRatio = 0.022f, gapRatio = 0.012f),
    AIRY(marginRatio = 0.055f, gapRatio = 0.028f)
}

/**
 * Normalized pan offset inside a center-cropped collage slot (`-1f..+1f` along overflow axis).
 */
data class CollageSlotOffset(
    val offsetX: Float = 0f,
    val offsetY: Float = 0f
) {
    fun clamped(): CollageSlotOffset = CollageSlotOffset(
        offsetX = offsetX.coerceIn(-1f, 1f),
        offsetY = offsetY.coerceIn(-1f, 1f)
    )

    companion object {
        val CENTER = CollageSlotOffset(0f, 0f)
    }
}

/**
 * Complete pure-domain specification for rendering or exporting an editorial Collage.
 */
data class CollageSpec(
    val layout: CollageLayoutType = CollageLayoutType.DIPTYCH_SIDE,
    val aspectRatio: CollageAspectRatio = CollageAspectRatio.FEED_4_5,
    val paper: CollagePaperStyle = CollagePaperStyle.WHITE,
    val spacing: CollageSpacing = CollageSpacing.AIRY,
    val showFooterStamp: Boolean = false,
    val unifiedPresetId: String? = null,
    val slotUris: List<MediaUri?> = listOf(null, null),
    val slotOffsets: List<CollageSlotOffset> = listOf(CollageSlotOffset.CENTER, CollageSlotOffset.CENTER)
) {
    val activeSlotUris: List<MediaUri?>
        get() = List(layout.slotCount) { idx -> slotUris.getOrNull(idx) }

    val activeSlotOffsets: List<CollageSlotOffset>
        get() = List(layout.slotCount) { idx -> (slotOffsets.getOrNull(idx) ?: CollageSlotOffset.CENTER).clamped() }

    val isReadyToExport: Boolean
        get() = activeSlotUris.all { it != null && it.value.isNotBlank() }
}
