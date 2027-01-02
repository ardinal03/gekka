package com.aex.gekka.domain.preset

import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.ColorGradeParams
import com.aex.gekka.domain.model.ExtensionMode
import com.aex.gekka.domain.model.GekkaConstants.Storage
import com.aex.gekka.domain.model.GlowStyle
import com.aex.gekka.domain.model.GrainLevel
import com.aex.gekka.domain.model.HardwareRecipe
import com.aex.gekka.domain.model.OpticalFxState
import com.aex.gekka.domain.model.PresetCategory

/**
 * Curated 17-preset catalog ("Pro Engine, Point-and-Shoot Simplicity") backed by precision
 * bundled 17³ `.cube` 3D Film LUTs (`asset://luts/<id>.cube`) across 3 character tabs
 * (`ANALOG`, `CCD_2000S`, `MODERN`) with 5 starred Daily Picks, tailored [GlowStyle] profiles,
 * and decoupled curated Optical FX auto-pairing defaults.
 */
object BuiltInPresets {

    // --- Tab 1: ANALOG (7 Classic Film Stocks) ---

    val GOLD_200 = CameraPreset(
        id = "gold_200",
        name = "Gold 200",
        taglineId = "Hangat keemasan; paling aman untuk sore hari & foto orang.",
        category = PresetCategory.ANALOG,
        grade = ColorGradeParams(
            clarity = -0.10f,
            grainAmount = GrainLevel.SOFT.shaderAmount,
            vignetteAmount = 0.12f,
            glowStyle = GlowStyle.GOLDEN_BLOOM,
            highlightRollOff = 0.60f,
            skinProtection = 0.44f,
            chromaticAberration = 0.0011f
        ),
        hardware = HardwareRecipe(preferredExtension = ExtensionMode.AUTO, reduceEdgeSharpening = true),
        defaultOpticalFx = OpticalFxState(grain = GrainLevel.SOFT, glowEnabled = false, dateStampEnabled = false),
        lutAssetPath = Storage.bundledLutPath("gold_200"),
        isDailyPick = true,
        isFavorite = true
    )

    val SUPERIA_400 = CameraPreset(
        id = "superia_400",
        name = "Superia 400",
        taglineId = "Warna segar & kontras; cocok untuk jalanan & cuaca mendung.",
        category = PresetCategory.ANALOG,
        grade = ColorGradeParams(
            clarity = 0.06f,
            grainAmount = GrainLevel.SOFT.shaderAmount,
            vignetteAmount = 0.15f,
            glowStyle = GlowStyle.PRO_MIST,
            highlightRollOff = 0.50f,
            skinProtection = 0.32f,
            chromaticAberration = 0.0012f
        ),
        hardware = HardwareRecipe(preferredExtension = ExtensionMode.AUTO, reduceEdgeSharpening = true),
        defaultOpticalFx = OpticalFxState(grain = GrainLevel.SOFT, glowEnabled = false, dateStampEnabled = false),
        lutAssetPath = Storage.bundledLutPath("superia_400")
    )

    val CINE_800T = CameraPreset(
        id = "cine_800t",
        name = "Cine 800T",
        taglineId = "Nuansa film malam; memunculkan pendar merah pada lampu kota.",
        category = PresetCategory.ANALOG,
        grade = ColorGradeParams(
            clarity = 0.02f,
            grainAmount = GrainLevel.SOFT.shaderAmount,
            halationAmount = 0.30f,
            vignetteAmount = 0.22f,
            glowStyle = GlowStyle.EMULSION_RED,
            highlightRollOff = 0.64f,
            skinProtection = 0.52f,
            chromaticAberration = 0.0014f
        ),
        hardware = HardwareRecipe(preferredExtension = ExtensionMode.AUTO, reduceEdgeSharpening = true),
        defaultOpticalFx = OpticalFxState(grain = GrainLevel.SOFT, glowEnabled = true, dateStampEnabled = false),
        lutAssetPath = Storage.bundledLutPath("cine_800t"),
        isDailyPick = true,
        isFavorite = true
    )

    val KODA_64 = CameraPreset(
        id = "koda_64",
        name = "Koda 64",
        taglineId = "Warna klasik & tegas; pas untuk bangunan & cahaya matahari terik.",
        category = PresetCategory.ANALOG,
        grade = ColorGradeParams(
            clarity = 0.12f,
            vignetteAmount = 0.18f,
            glowStyle = GlowStyle.GOLDEN_BLOOM,
            highlightRollOff = 0.52f,
            skinProtection = 0.28f,
            chromaticAberration = 0.0010f
        ),
        hardware = HardwareRecipe(preferredExtension = ExtensionMode.AUTO, reduceEdgeSharpening = true),
        defaultOpticalFx = OpticalFxState(grain = GrainLevel.OFF, glowEnabled = false, dateStampEnabled = false),
        lutAssetPath = Storage.bundledLutPath("koda_64")
    )

    val VELVIA_50 = CameraPreset(
        id = "velvia_50",
        name = "Velvia 50",
        taglineId = "Warna sangat hidup & dramatis; ideal untuk pemandangan alam & langit.",
        category = PresetCategory.ANALOG,
        grade = ColorGradeParams(
            clarity = 0.10f,
            vignetteAmount = 0.14f,
            glowStyle = GlowStyle.GOLDEN_BLOOM,
            highlightRollOff = 0.58f,
            skinProtection = 0.24f,
            chromaticAberration = 0.0010f
        ),
        hardware = HardwareRecipe(preferredExtension = ExtensionMode.AUTO, reduceEdgeSharpening = true),
        defaultOpticalFx = OpticalFxState(grain = GrainLevel.OFF, glowEnabled = false, dateStampEnabled = false),
        lutAssetPath = Storage.bundledLutPath("velvia_50")
    )

    val HP5_400_BW = CameraPreset(
        id = "hp5_400_bw",
        name = "HP5 400 (B&W)",
        taglineId = "Hitam putih klasik yang lembut; bagus untuk ekspresi & candid.",
        category = PresetCategory.ANALOG,
        grade = ColorGradeParams(
            saturation = 0.0f,
            clarity = -0.04f,
            grainAmount = GrainLevel.SOFT.shaderAmount,
            vignetteAmount = 0.18f,
            glowStyle = GlowStyle.PRO_MIST,
            highlightRollOff = 0.56f
        ),
        hardware = HardwareRecipe(preferredExtension = ExtensionMode.AUTO, reduceEdgeSharpening = true),
        defaultOpticalFx = OpticalFxState(grain = GrainLevel.SOFT, glowEnabled = false, dateStampEnabled = false),
        lutAssetPath = Storage.bundledLutPath("hp5_400_bw")
    )

    val TRIX_400_BW = CameraPreset(
        id = "trix_400_bw",
        name = "Tri-X 400 (B&W)",
        taglineId = "Hitam putih tegas & dramatis; cocok untuk permainan bayangan.",
        category = PresetCategory.ANALOG,
        grade = ColorGradeParams(
            saturation = 0.0f,
            clarity = 0.18f,
            grainAmount = GrainLevel.COARSE.shaderAmount,
            vignetteAmount = 0.26f,
            glowStyle = GlowStyle.PRO_MIST,
            highlightRollOff = 0.44f
        ),
        hardware = HardwareRecipe(preferredExtension = ExtensionMode.AUTO, reduceEdgeSharpening = true),
        defaultOpticalFx = OpticalFxState(grain = GrainLevel.COARSE, glowEnabled = false, dateStampEnabled = false),
        lutAssetPath = Storage.bundledLutPath("trix_400_bw")
    )

    // --- Tab 2: 2000s CCD (5 Digicam & Classic Digital Looks) ---

    val CYBER_2004 = CameraPreset(
        id = "cyber_2004",
        name = "Cyber 2004",
        taglineId = "Vibe kamera digital awal 2000-an; pas untuk hangout bareng teman.",
        category = PresetCategory.CCD_2000S,
        grade = ColorGradeParams(
            clarity = 0.04f,
            grainAmount = GrainLevel.SOFT.shaderAmount,
            vignetteAmount = 0.14f,
            glowStyle = GlowStyle.NEON_MIST,
            highlightRollOff = 0.46f,
            skinProtection = 0.46f,
            chromaticAberration = 0.0018f
        ),
        hardware = HardwareRecipe(preferredExtension = ExtensionMode.AUTO, reduceEdgeSharpening = true),
        defaultOpticalFx = OpticalFxState(grain = GrainLevel.SOFT, glowEnabled = false, dateStampEnabled = false),
        lutAssetPath = Storage.bundledLutPath("cyber_2004"),
        isDailyPick = true,
        isFavorite = true
    )

    val FINEPIX_CHROME = CameraPreset(
        id = "finepix_chrome",
        name = "FinePix Chrome",
        taglineId = "Warna retro cerah & unik; cocok untuk kafe & objek warna-warni.",
        category = PresetCategory.CCD_2000S,
        grade = ColorGradeParams(
            clarity = 0.10f,
            vignetteAmount = 0.10f,
            glowStyle = GlowStyle.GOLDEN_BLOOM,
            highlightRollOff = 0.48f,
            skinProtection = 0.30f,
            chromaticAberration = 0.0016f
        ),
        hardware = HardwareRecipe(preferredExtension = ExtensionMode.AUTO, reduceEdgeSharpening = true),
        defaultOpticalFx = OpticalFxState(grain = GrainLevel.OFF, glowEnabled = false, dateStampEnabled = false),
        lutAssetPath = Storage.bundledLutPath("finepix_chrome")
    )

    val DV_CAM_2001 = CameraPreset(
        id = "dv_cam_2001",
        name = "DV Cam 2001",
        taglineId = "Nuansa rekaman camcorder lama; santai & nostalgik.",
        category = PresetCategory.CCD_2000S,
        grade = ColorGradeParams(
            clarity = -0.25f,
            grainAmount = GrainLevel.COARSE.shaderAmount,
            halationAmount = 0.24f,
            vignetteAmount = 0.20f,
            glowStyle = GlowStyle.PRO_MIST,
            highlightRollOff = 0.50f,
            skinProtection = 0.40f,
            chromaticAberration = 0.0022f
        ),
        hardware = HardwareRecipe(
            preferredExtension = ExtensionMode.AUTO,
            preferredVideoFps = 30,
            reduceEdgeSharpening = true
        ),
        defaultOpticalFx = OpticalFxState(grain = GrainLevel.COARSE, glowEnabled = true, dateStampEnabled = false),
        lutAssetPath = Storage.bundledLutPath("dv_cam_2001")
    )

    val DSLR_CLASSIC = CameraPreset(
        id = "dslr_classic",
        name = "DSLR Classic",
        taglineId = "Warna natural kamera profesional era 2000-an; pas untuk foto portrait.",
        category = PresetCategory.CCD_2000S,
        grade = ColorGradeParams(
            clarity = -0.08f,
            vignetteAmount = 0.12f,
            glowStyle = GlowStyle.PRO_MIST,
            highlightRollOff = 0.52f,
            skinProtection = 0.36f,
            chromaticAberration = 0.0010f
        ),
        hardware = HardwareRecipe(preferredExtension = ExtensionMode.AUTO, reduceEdgeSharpening = true),
        defaultOpticalFx = OpticalFxState(grain = GrainLevel.OFF, glowEnabled = false, dateStampEnabled = false),
        lutAssetPath = Storage.bundledLutPath("dslr_classic")
    )

    val PARTY_FLASH = CameraPreset(
        id = "party_flash",
        name = "Party Flash",
        taglineId = "Efek kamera saku dengan flash malam hari (nyalakan flash).",
        category = PresetCategory.CCD_2000S,
        grade = ColorGradeParams(
            clarity = 0.08f,
            grainAmount = GrainLevel.SOFT.shaderAmount,
            halationAmount = 0.24f,
            vignetteAmount = 0.24f,
            glowStyle = GlowStyle.PRO_MIST,
            highlightRollOff = 0.62f,
            skinProtection = 0.44f,
            chromaticAberration = 0.0019f
        ),
        hardware = HardwareRecipe(preferredExtension = ExtensionMode.AUTO, reduceEdgeSharpening = true),
        defaultOpticalFx = OpticalFxState(grain = GrainLevel.SOFT, glowEnabled = true, dateStampEnabled = false),
        lutAssetPath = Storage.bundledLutPath("party_flash")
    )

    // --- Tab 3: MODERN (5 Clean & Cinematic Looks) ---

    val CINEMA_2383 = CameraPreset(
        id = "cinema_2383",
        name = "Cinema 2383",
        taglineId = "Tampilan ala film layar lebar; warna kulit tetap bersih & natural.",
        category = PresetCategory.MODERN,
        grade = ColorGradeParams(
            clarity = 0.02f,
            grainAmount = GrainLevel.SOFT.shaderAmount,
            vignetteAmount = 0.18f,
            glowStyle = GlowStyle.EMULSION_RED,
            highlightRollOff = 0.62f,
            skinProtection = 0.50f
        ),
        hardware = HardwareRecipe(
            preferredExtension = ExtensionMode.AUTO,
            preferredVideoFps = 30,
            reduceEdgeSharpening = true
        ),
        defaultOpticalFx = OpticalFxState(grain = GrainLevel.SOFT, glowEnabled = false, dateStampEnabled = false),
        lutAssetPath = Storage.bundledLutPath("cinema_2383"),
        isDailyPick = true,
        isFavorite = true
    )

    val DOCU_NEUTRAL = CameraPreset(
        id = "docu_neutral",
        name = "Docu Neutral",
        taglineId = "Warna jujur & rapi tanpa berlebihan; cocok untuk travel & makanan.",
        category = PresetCategory.MODERN,
        grade = ColorGradeParams(
            clarity = -0.04f,
            vignetteAmount = 0.08f,
            glowStyle = GlowStyle.PRO_MIST,
            highlightRollOff = 0.36f,
            skinProtection = 0.22f
        ),
        hardware = HardwareRecipe(preferredExtension = ExtensionMode.AUTO, reduceEdgeSharpening = true),
        defaultOpticalFx = OpticalFxState(grain = GrainLevel.OFF, glowEnabled = false, dateStampEnabled = false),
        lutAssetPath = Storage.bundledLutPath("docu_neutral"),
        isDailyPick = true,
        isFavorite = true
    )

    val EDITORIAL_MATTE = CameraPreset(
        id = "editorial_matte",
        name = "Editorial Matte",
        taglineId = "Lembut ala majalah modern; pas untuk outfit & interior.",
        category = PresetCategory.MODERN,
        grade = ColorGradeParams(
            clarity = -0.14f,
            halationAmount = 0.22f,
            vignetteAmount = 0.14f,
            glowStyle = GlowStyle.PRO_MIST,
            highlightRollOff = 0.58f,
            skinProtection = 0.34f
        ),
        hardware = HardwareRecipe(preferredExtension = ExtensionMode.AUTO, reduceEdgeSharpening = true),
        defaultOpticalFx = OpticalFxState(grain = GrainLevel.OFF, glowEnabled = true, dateStampEnabled = false),
        lutAssetPath = Storage.bundledLutPath("editorial_matte")
    )

    val NEON_NIGHT = CameraPreset(
        id = "neon_night",
        name = "Neon Night",
        taglineId = "Sentuhan biru-ungu modern untuk suasana kota di malam hari.",
        category = PresetCategory.MODERN,
        grade = ColorGradeParams(
            clarity = 0.08f,
            halationAmount = 0.26f,
            vignetteAmount = 0.22f,
            glowStyle = GlowStyle.NEON_MIST,
            highlightRollOff = 0.56f,
            skinProtection = 0.48f
        ),
        hardware = HardwareRecipe(preferredExtension = ExtensionMode.AUTO, reduceEdgeSharpening = true),
        defaultOpticalFx = OpticalFxState(grain = GrainLevel.OFF, glowEnabled = true, dateStampEnabled = false),
        lutAssetPath = Storage.bundledLutPath("neon_night")
    )

    val LEICA_MONO_BW = CameraPreset(
        id = "leica_mono_bw",
        name = "Leica Mono (B&W)",
        taglineId = "Hitam putih bersih & tajam; cocok untuk arsitektur & minimalis.",
        category = PresetCategory.MODERN,
        grade = ColorGradeParams(
            saturation = 0.0f,
            clarity = 0.25f,
            vignetteAmount = 0.16f,
            glowStyle = GlowStyle.PRO_MIST,
            highlightRollOff = 0.34f
        ),
        hardware = HardwareRecipe(preferredExtension = ExtensionMode.AUTO, reduceEdgeSharpening = true),
        defaultOpticalFx = OpticalFxState(grain = GrainLevel.OFF, glowEnabled = false, dateStampEnabled = false),
        lutAssetPath = Storage.bundledLutPath("leica_mono_bw")
    )

    val DEFAULT: CameraPreset = DOCU_NEUTRAL

    val ALL: List<CameraPreset> = listOf(
        // Analog (7)
        GOLD_200,
        SUPERIA_400,
        CINE_800T,
        KODA_64,
        VELVIA_50,
        HP5_400_BW,
        TRIX_400_BW,
        // 2000s CCD (5)
        CYBER_2004,
        FINEPIX_CHROME,
        DV_CAM_2001,
        DSLR_CLASSIC,
        PARTY_FLASH,
        // Modern (5)
        CINEMA_2383,
        DOCU_NEUTRAL,
        EDITORIAL_MATTE,
        NEON_NIGHT,
        LEICA_MONO_BW
    )

    val DAILY_PICKS: List<CameraPreset> = ALL.filter { it.isDailyPick }

    fun findById(id: String): CameraPreset? {
        val migratedId = LegacyPresetIdMigrator.migrateOrKeep(id.trim())
        return ALL.firstOrNull { it.id == migratedId }
    }
}
