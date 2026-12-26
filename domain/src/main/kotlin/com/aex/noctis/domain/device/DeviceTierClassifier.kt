package com.aex.noctis.domain.device

import com.aex.noctis.domain.model.DeviceIdentity
import com.aex.noctis.domain.model.DeviceTier
import com.aex.noctis.domain.model.NoctisConstants
import java.util.Locale

/**
 * Pure 3-Tier Device Compatibility classifier for Noctis:
 * - Tier 1: Galaxy S25 Ultra (Hero calibration)
 * - Tier 2: Verified Samsung Galaxy Flagships (S22-S25 series & Z Fold/Flip 4-7)
 * - Tier 3: Standard Android 12+ fallback (graceful adaptive mode, never hard-blocked)
 */
object DeviceTierClassifier {

    private data class FlagshipRule(val prefix: String, val marketingName: String, val isHero: Boolean = false)

    private val samsungFlagshipRules = listOf(
        FlagshipRule("SM-S938", "Galaxy S25 Ultra", isHero = true),
        FlagshipRule("SM-S936", "Galaxy S25+"),
        FlagshipRule("SM-S931", "Galaxy S25"),
        FlagshipRule("SM-S937", "Galaxy S25 Edge"),
        FlagshipRule("SM-S928", "Galaxy S24 Ultra"),
        FlagshipRule("SM-S926", "Galaxy S24+"),
        FlagshipRule("SM-S921", "Galaxy S24"),
        FlagshipRule("SM-S918", "Galaxy S23 Ultra"),
        FlagshipRule("SM-S916", "Galaxy S23+"),
        FlagshipRule("SM-S911", "Galaxy S23"),
        FlagshipRule("SM-S908", "Galaxy S22 Ultra"),
        FlagshipRule("SM-S906", "Galaxy S22+"),
        FlagshipRule("SM-S901", "Galaxy S22"),
        FlagshipRule("SM-F966", "Galaxy Z Fold7"),
        FlagshipRule("SM-F956", "Galaxy Z Fold6"),
        FlagshipRule("SM-F946", "Galaxy Z Fold5"),
        FlagshipRule("SM-F936", "Galaxy Z Fold4"),
        FlagshipRule("SM-F766", "Galaxy Z Flip7"),
        FlagshipRule("SM-F741", "Galaxy Z Flip6"),
        FlagshipRule("SM-F731", "Galaxy Z Flip5"),
        FlagshipRule("SM-F721", "Galaxy Z Flip4")
    )

    fun classify(manufacturer: String, model: String): DeviceIdentity {
        val cleanManufacturer = manufacturer.trim()
        val normalizedModel = model.trim().uppercase(Locale.ROOT)
        val isSamsung = cleanManufacturer.equals(NoctisConstants.Device.SAMSUNG_MANUFACTURER, ignoreCase = true)

        if (isSamsung) {
            val match = samsungFlagshipRules.firstOrNull { normalizedModel.startsWith(it.prefix) }
            if (match != null) {
                return DeviceIdentity(
                    manufacturer = cleanManufacturer,
                    modelCode = normalizedModel,
                    marketingName = match.marketingName,
                    tier = if (match.isHero) DeviceTier.HERO_S25_ULTRA else DeviceTier.VERIFIED_GALAXY_FLAGSHIP,
                    applySamsungOverSharpenMitigation = true
                )
            }
        }

        val fallbackName = listOf(cleanManufacturer, model.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" ")
            .ifEmpty { NoctisConstants.Device.FALLBACK_DEVICE_NAME }

        return DeviceIdentity(
            manufacturer = cleanManufacturer,
            modelCode = normalizedModel,
            marketingName = fallbackName,
            tier = DeviceTier.STANDARD_ANDROID,
            applySamsungOverSharpenMitigation = isSamsung
        )
    }
}
