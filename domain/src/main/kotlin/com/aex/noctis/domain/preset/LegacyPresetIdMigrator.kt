package com.aex.noctis.domain.preset

/**
 * Pure domain migrator mapping the legacy 12 preset IDs to the consolidated v3 17-preset catalog.
 * Ensures saved user favorites and `lastSelectedPresetId` seamlessly migrate with zero broken IDs.
 */
object LegacyPresetIdMigrator {

    private val LEGACY_TO_V3: Map<String, String> = mapOf(
        "leica_natural" to BuiltInPresets.DOCU_NEUTRAL.id,
        "clean_daylight" to BuiltInPresets.DOCU_NEUTRAL.id,
        "soft_portrait" to BuiltInPresets.DSLR_CLASSIC.id,
        "golden_skin" to BuiltInPresets.GOLD_200.id,
        "portra_warm" to BuiltInPresets.GOLD_200.id,
        "fuji_classic" to BuiltInPresets.SUPERIA_400.id,
        "kyoto_night" to BuiltInPresets.CINE_800T.id,
        "concert_5x" to BuiltInPresets.NEON_NIGHT.id,
        "cafe_moody" to BuiltInPresets.EDITORIAL_MATTE.id,
        "food_pop" to BuiltInPresets.FINEPIX_CHROME.id,
        "cinema_teal" to BuiltInPresets.CINEMA_2383.id,
        "noir_bw" to BuiltInPresets.TRIX_400_BW.id
    )

    fun migrateOrKeep(presetId: String): String = LEGACY_TO_V3[presetId] ?: presetId

    fun migrateSet(presetIds: Collection<String>): Set<String> =
        presetIds.mapTo(linkedSetOf(), ::migrateOrKeep)
}
