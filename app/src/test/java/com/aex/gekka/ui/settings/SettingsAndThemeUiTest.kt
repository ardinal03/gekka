package com.aex.gekka.ui.settings

import androidx.compose.ui.graphics.Color
import com.aex.gekka.ui.theme.GekkaIcons
import com.aex.gekka.ui.theme.GekkaTypography
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsAndThemeUiTest {

    @Test
    fun `GekkaTypography does not hardcode colors so LocalContentColor contrast is preserved`() {
        val styles = listOf(
            GekkaTypography.displayLarge,
            GekkaTypography.displayMedium,
            GekkaTypography.displaySmall,
            GekkaTypography.headlineLarge,
            GekkaTypography.headlineMedium,
            GekkaTypography.headlineSmall,
            GekkaTypography.titleLarge,
            GekkaTypography.titleMedium,
            GekkaTypography.titleSmall,
            GekkaTypography.bodyLarge,
            GekkaTypography.bodyMedium,
            GekkaTypography.bodySmall,
            GekkaTypography.labelLarge,
            GekkaTypography.labelMedium,
            GekkaTypography.labelSmall
        )
        styles.forEach { style ->
            assertEquals(Color.Unspecified, style.color)
        }
    }

    @Test
    fun `isUserImportedLutPath detects user imported lut filenames and excludes bundled assets`() {
        assertTrue(isUserImportedLutPath("lut_abcd1234.cube"))
        assertFalse(isUserImportedLutPath("asset://luts/film.cube"))
        assertFalse(isUserImportedLutPath(null))
        assertFalse(isUserImportedLutPath(""))
    }

    @Test
    fun `GekkaIcons initializes safely under publication mode`() {
        assertNotNull(GekkaIcons.ArrowBack)
        assertNotNull(GekkaIcons.DeleteOutline)
        assertNotNull(GekkaIcons.Edit)
    }
}
