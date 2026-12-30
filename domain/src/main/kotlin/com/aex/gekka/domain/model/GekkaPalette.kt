package com.aex.gekka.domain.model

/**
 * Framework-independent ARGB color palette shared across `:app` Compose theme and `:data` renderers.
 * Mirrors `app/src/main/res/values/colors.xml`.
 */
object GekkaPalette {
    const val BACKGROUND_PURE: Long = 0xFF000000L
    const val SURFACE_ELEVATED: Long = 0xFF121214L
    const val SURFACE_PILL: Long = 0xCC1F1F24L
    const val ACCENT_AMBER: Long = 0xFFE5A93BL
    const val ACCENT_SHUTTER_RED: Long = 0xFFE53935L
    const val TEXT_PRIMARY: Long = 0xFFF5F5F7L
    const val TEXT_SECONDARY: Long = 0xFF9A9AA3L
    const val DIVIDER_SUBTLE: Long = 0xFF26262CL

    // Signature Frame editorial palette
    const val FRAME_BG_WHITE: Long = 0xFFFAFAFAL
    const val FRAME_BG_MATTE_BLACK: Long = 0xFF0B0B0DL
    const val FRAME_BG_POLAROID: Long = 0xFFF6F2E9L
    const val FRAME_BG_FILM: Long = 0xFF101012L
    const val FRAME_PRIMARY_LIGHT_BG: Long = 0xFF141416L
    const val FRAME_PRIMARY_DARK_BG: Long = 0xFFF5F5F7L
    const val FRAME_SECONDARY_LIGHT_BG: Long = 0xFF52525BL
    const val FRAME_SECONDARY_DARK_BG: Long = 0xFFA1A1AAL
    const val FRAME_POLAROID_TEXT: Long = 0xFF3E3A34L
    const val FRAME_FILM_SPROCKET: Long = 0xFF2B2B31L
    const val FRAME_FILM_EDGE_MARK: Long = 0xFFD99A38L
}
