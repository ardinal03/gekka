package com.aex.noctis.domain.device

import com.aex.noctis.domain.model.DeviceIdentity
import com.aex.noctis.domain.model.DeviceTier

/**
 * Pure 3-Tier Device Compatibility classifier for Noctis:
 * - Tier 1: Galaxy S25 Ultra (Hero calibration)
 * - Tier 2: Verified Samsung Galaxy Flagships (S22-S25 series & Z Fold/Flip 4-7)
 * - Tier 3: Standard Android 12+ fallback (graceful adaptive mode, never hard-blocked)
 */
object DeviceTierClassifier {

    private data class FlagshipRule(val prefix: String, val marketingName: String, val isHero: Boolean = false)

    private val samsungFlagshipRules = listOf(
        // Galaxy S25 series
        FlagshipRule("SM-S938", "Galaxy S25 Ultra", isHero = true),
        FlagshipRule("SM-S936", "Galaxy S25+"),
        FlagshipRule("SM-S931", "Galaxy S25"),
        FlagshipRule("SM-S937", "Galaxy S25 Edge"),
        // Galaxy S24 series
        FlagshipRule("SM-S928", "Galaxy S24 Ultra"),
        FlagshipRule("SM-S926", "Galaxy S24+"),
        FlagshipRule("SM-S921", "Galaxy S24"),
        // Galaxy S23 series
        FlagshipRule("SM-S918", "Galaxy S23 Ultra"),
        FlagshipRule("SM-S916", "Galaxy S23+"),
        FlagshipRule("SM-S911", "Galaxy S23"),
        // Galaxy S22 series
        FlagshipRule("SM-S908", "Galaxy S22 Ultra"),
        FlagshipRule("SM-S906", "Galaxy S22+"),
        FlagshipRule("SM-S901", "Galaxy S22"),
        // Galaxy Z Fold 4 - 7
        FlagshipRule("SM-F966", "Galaxy Z Fold7"),
        FlagshipRule("SM-F956", "Galaxy Z Fold6"),
        FlagshipRule("SM-F946", "Galaxy Z Fold5"),
        FlagshipRule("SM-F936", "Galaxy Z Fold4"),
        // Galaxy Z Flip 4 - 7
        FlagshipRule("SM-F766", "Galaxy Z Flip7"),
        FlagshipRule("SM-F741", "Galaxy Z Flip6"),
        FlagshipRule("SM-F731", "Galaxy Z Flip5"),
        FlagshipRule("SM-F721", "Galaxy Z Flip4")
    )

    fun classify(manufacturer: String, model: String): DeviceIdentity {
        val cleanManufacturer = manufacturer.trim()
        val normalizedModel = model.trim().uppercase()
        val isSamsung = cleanManufacturer.equals("samsung", ignoreCase = true)

        if (isSamsung) {
            val match = samsungFlagshipRules.firstOrNull { normalizedModel.startsWith(it.prefix) }
            if (match != null) {
                return if (match.isHero) {
                    DeviceIdentity(
                        manufacturer = cleanManufacturer,
                        modelCode = normalizedModel,
                        marketingName = match.marketingName,
                        tier = DeviceTier.HERO_S25_ULTRA,
                        statusBadgeId = "Terkalibrasi Penuh: ${match.marketingName}",
                        applySamsungOverSharpenMitigation = true
                    )
                } else {
                    DeviceIdentity(
                        manufacturer = cleanManufacturer,
                        modelCode = normalizedModel,
                        marketingName = match.marketingName,
                        tier = DeviceTier.VERIFIED_GALAXY_FLAGSHIP,
                        statusBadgeId = "Verified Galaxy Flagship: ${match.marketingName}",
                        applySamsungOverSharpenMitigation = true
                    )
                }
            }
        }

        val fallbackName = listOf(cleanManufacturer, model.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" ")
            .ifEmpty { "Android Device" }

        return DeviceIdentity(
            manufacturer = cleanManufacturer,
            modelCode = normalizedModel,
            marketingName = fallbackName,
            tier = DeviceTier.STANDARD_ANDROID,
            statusBadgeId = "Dioptimalkan untuk Samsung Galaxy Flagship — Mode Standar",
            applySamsungOverSharpenMitigation = isSamsung
        )
    }
}
