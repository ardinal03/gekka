package com.aex.gekka

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Whole-application automated integrity & regression verifier:
 * - 100% EN (`values/strings.xml`) <-> ID (`values-in/strings.xml`) string/plural key & format-specifier parity.
 * - Offline bundled typography TTF files exist and are non-empty.
 * - Locale config, AndroidManifest privacy/security guardrails, and zero production Log/println/GPS leaks.
 */
class WholeAppIntegrityTest {

    private fun resolveProjectRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: ".")
        repeat(4) {
            if (File(dir, "settings.gradle.kts").exists()) return dir
            dir = dir.parentFile ?: return dir
        }
        error("Unable to locate Gekka project root from ${System.getProperty("user.dir")}")
    }

    @Test
    fun `EN and ID string and plural catalogs have 100 percent key and format-specifier parity`() {
        val root = resolveProjectRoot()
        val enFile = File(root, "app/src/main/res/values/strings.xml")
        val idFile = File(root, "app/src/main/res/values-in/strings.xml")
        assertTrue("Missing EN strings.xml", enFile.exists())
        assertTrue("Missing ID values-in/strings.xml", idFile.exists())

        val enStrings = parseStrings(enFile)
        val idStrings = parseStrings(idFile)
        assertEquals("Missing keys in ID strings", emptySet<String>(), enStrings.keys - idStrings.keys)
        assertEquals("Extra keys in ID strings", emptySet<String>(), idStrings.keys - enStrings.keys)
        assertEquals("Gekka", enStrings["app_name"])
        assertEquals("Gekka", idStrings["app_name"])
        assertEquals("GEKKA", enStrings["brand_wordmark"])
        assertEquals("GEKKA", idStrings["brand_wordmark"])
        assertEquals("DCIM/Gekka", enStrings["editor_info_location_gekka"])
        assertEquals("DCIM/Gekka", idStrings["editor_info_location_gekka"])

        val placeholderRegex = Regex("%\\d+\\$(?:\\.\\d+)?[sdf]")
        for ((key, enVal) in enStrings) {
            val idVal = idStrings.getValue(key)
            assertTrue("Blank EN string for $key", enVal.isNotBlank())
            assertTrue("Blank ID string for $key", idVal.isNotBlank())
            val enPlaceholders = placeholderRegex.findAll(enVal).map { it.value }.sorted().toList()
            val idPlaceholders = placeholderRegex.findAll(idVal).map { it.value }.sorted().toList()
            assertEquals("Format placeholder mismatch for key '$key'", enPlaceholders, idPlaceholders)
        }

        val enPlurals = parsePlurals(enFile)
        val idPlurals = parsePlurals(idFile)
        assertEquals("Plurals key parity mismatch", enPlurals.keys, idPlurals.keys)
        for ((key, enItems) in enPlurals) {
            assertTrue("EN plural '$key' must define 'other'", enItems.containsKey("other"))
            assertTrue("ID plural '$key' must define 'other'", idPlurals.getValue(key).containsKey("other"))
        }
    }

    @Test
    fun `all 6 offline custom font TTF assets and locales_config exist`() {
        val root = resolveProjectRoot()
        val requiredFonts = listOf(
            "plus_jakarta_sans_regular.ttf",
            "plus_jakarta_sans_medium.ttf",
            "plus_jakarta_sans_semibold.ttf",
            "plus_jakarta_sans_bold.ttf",
            "jetbrains_mono_medium.ttf",
            "jetbrains_mono_semibold.ttf"
        )
        for (fontName in requiredFonts) {
            val file = File(root, "app/src/main/res/font/$fontName")
            assertTrue("Missing offline font: $fontName", file.exists())
            assertTrue("Font file too small/corrupt: $fontName", file.length() > 10_000L)
        }

        val localesConfig = File(root, "app/src/main/res/xml/locales_config.xml")
        assertTrue("Missing locales_config.xml", localesConfig.exists())
        val content = localesConfig.readText(Charsets.UTF_8)
        assertTrue(content.contains("android:name=\"en\""))
        assertTrue(content.contains("android:name=\"id\""))
    }

    @Test
    fun `AndroidManifest enforces Play Store privacy, offline policy, and portrait camera lock`() {
        val root = resolveProjectRoot()
        val manifest = File(root, "app/src/main/AndroidManifest.xml").readText(Charsets.UTF_8)

        val forbiddenPermissions = listOf(
            "READ_MEDIA_IMAGES",
            "READ_MEDIA_VIDEO",
            "READ_EXTERNAL_STORAGE",
            "WRITE_EXTERNAL_STORAGE",
            "ACCESS_FINE_LOCATION",
            "ACCESS_COARSE_LOCATION",
            "android.permission.INTERNET"
        )
        for (perm in forbiddenPermissions) {
            assertFalse("Forbidden permission found in manifest: $perm", manifest.contains("uses-permission android:name=\"$perm\"") || manifest.contains("android.permission.$perm"))
        }
        assertTrue("allowBackup must be false", manifest.contains("android:allowBackup=\"false\""))
        assertTrue("enableOnBackInvokedCallback must be true", manifest.contains("android:enableOnBackInvokedCallback=\"true\""))
        assertFalse("No activity may disable predictive back", manifest.contains("enableOnBackInvokedCallback=\"false\""))
        assertTrue("MainActivity must declare portrait orientation", manifest.contains("android:screenOrientation=\"portrait\""))
        assertTrue("localeConfig must be wired", manifest.contains("android:localeConfig=\"@xml/locales_config\""))
    }

    @Test
    fun `production Kotlin sources contain zero Log, println, or GPS EXIF writes`() {
        val root = resolveProjectRoot()
        val sourceRoots = listOf(
            File(root, "domain/src/main"),
            File(root, "data/src/main"),
            File(root, "engine/src/main"),
            File(root, "app/src/main")
        )
        val violations = mutableListOf<String>()
        for (srcRoot in sourceRoots) {
            srcRoot.walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .forEach { file ->
                    val text = file.readText(Charsets.UTF_8)
                    val rel = file.relativeTo(root).path
                    if (text.contains("android.util.Log")) violations += "$rel: android.util.Log import/usage"
                    if (Regex("\\bprintln\\s*\\(").containsMatchIn(text)) violations += "$rel: println() call"
                    if (text.contains("setGpsInfo(") || text.contains("setLatLong(")) {
                        violations += "$rel: GPS EXIF writer call"
                    }
                    if (text.contains("TAG_GPS_")) {
                        val isStripOnlyMediaStoreSaver = rel.endsWith("MediaStoreSaver.kt") &&
                            text.contains("GPS_EXIF_TAGS.forEach { tag -> exif.setAttribute(tag, null) }") &&
                            !Regex("setAttribute\\s*\\([^)]*TAG_GPS_[^,]*,\\s*(?!null)").containsMatchIn(text)
                        if (!isStripOnlyMediaStoreSaver) {
                            violations += "$rel: GPS EXIF tag usage"
                        }
                    }
                }
        }
        assertEquals("Production hygiene violations found", emptyList<String>(), violations)
    }

    private fun parseStrings(file: File): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        val map = linkedMapOf<String, String>()
        for (i in 0 until nodes.length) {
            val el = nodes.item(i) as Element
            map[el.getAttribute("name")] = el.textContent
        }
        return map
    }

    private fun parsePlurals(file: File): Map<String, Map<String, String>> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("plurals")
        val map = linkedMapOf<String, Map<String, String>>()
        for (i in 0 until nodes.length) {
            val el = nodes.item(i) as Element
            val items = linkedMapOf<String, String>()
            val itemNodes = el.getElementsByTagName("item")
            for (j in 0 until itemNodes.length) {
                val itemEl = itemNodes.item(j) as Element
                items[itemEl.getAttribute("quantity")] = itemEl.textContent
            }
            map[el.getAttribute("name")] = items
        }
        return map
    }
}
