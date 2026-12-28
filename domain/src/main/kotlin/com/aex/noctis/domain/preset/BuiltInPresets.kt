package com.aex.noctis.domain.preset

import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.domain.model.ColorGradeParams
import com.aex.noctis.domain.model.ExtensionMode
import com.aex.noctis.domain.model.GrainLevel
import com.aex.noctis.domain.model.HardwareRecipe
import com.aex.noctis.domain.model.OpticalFxState
import com.aex.noctis.domain.model.PresetCategory

/**
 * Curated 17-preset v3 catalog ("Pro Engine, Point-and-Shoot Simplicity") organized across
 * 3 character tabs (`ANALOG`, `CCD_2000S`, `MODERN`) with 5 starred Daily Picks, 1-line Indonesian
 * situation hints, and decoupled curated Optical FX auto-pairing defaults.
 */
object BuiltInPresets {

    // --- Tab 1: ANALOG (7 Classic Film Stocks) ---

    val GOLD_200 = CameraPreset(
        id = "gold_200",
        name = "Gold 200",
        taglineId = "Hangat keemasan; paling aman untuk sore hari & foto orang.",
        category = PresetCategory.ANALOG,
        grade = ColorGradeParams(
            exposureBias = 0.04f,
            contrast = 0.98f,
            highlights = -0.22f,
            shadows = 0.14f,
            warmth = 0.24f,
            tint = 0.05f,
            saturation = 0.98f,
            vibrance = 0.10f,
            clarity = -0.10f,
            grainAmount = GrainLevel.SOFT.shaderAmount,
            vignetteAmount = 0.12f,
            fadeBlack = 0.04f
        ),
        hardware = HardwareRecipe(preferredExtension = ExtensionMode.AUTO, reduceEdgeSharpening = true),
        defaultOpticalFx = OpticalFxState(grain = GrainLevel.SOFT, glowEnabled = false, dateStampEnabled = false),
        isDailyPick = true,
        isFavorite = true
    )

    val SUPERIA_400 = CameraPreset(
        id = "superia_400",
        name = "Superia 400",
        taglineId = "Warna segar & kontras; cocok untuk jalanan & cuaca mendung.",
        category = PresetCategory.ANALOG,
        grade = ColorGradeParams(
            exposureBias = -0.02f,
            contrast = 1.12f,
            highlights = -0.18f,
            shadows = -0.04f,
            warmth = -0.08f,
            tint = -0.07f,
            saturation = 0.96f,
            vibrance = 0.15f,
            clarity = 0.06f,
            grainAmount = GrainLevel.SOFT.shaderAmount,
            vignetteAmount = 0.15f,
            fadeBlack = 0.03f
        ),
        hardware = HardwareRecipe(preferredExtension = ExtensionMode.AUTO, reduceEdgeSharpening = true),
        defaultOpticalFx = OpticalFxState(grain = GrainLevel.SOFT, glowEnabled = false, dateStampEnabled = false)
    )

    val CINE_800T = CameraPreset(
        id = "cine_800t",
        name = "Cine 800T",
        taglineId = "Nuansa film malam; memunculkan pendar merah pada lampu kota.",
        category = PresetCategory.ANALOG,
        grade = ColorGradeParams(
            exposureBias = -0.08f,
            contrast = 1.14f,
            highlights = -0.52f,
            shadows = 0.18f,
            warmth = -0.16f,
            tint = 0.05f,
            saturation = 1.04f,
            vibrance = 0.12f,
            clarity = 0.02f,
            grainAmount = GrainLevel.SOFT.shaderAmount,
            halationAmount = 0.28f,
            vignetteAmount = 0.22f
        ),
        hardware = HardwareRecipe(preferredExtension = ExtensionMode.AUTO, reduceEdgeSharpening = true),
        defaultOpticalFx = OpticalFxState(grain = GrainLevel.SOFT, glowEnabled = true, dateStampEnabled = false),
        isDailyPick = true,
        isFavorite = true
    )

    val KODA_64 = CameraPreset(
        id = "koda_64",
        name = "Koda 64",
        taglineId = "Warna klasik & tegas; pas untuk bangunan & cahaya matahari terik.",
        category = PresetCategory.ANALOG,
        grade = ColorGradeParams(
            exposureBias = -0.04f,
            contrast = 1.18f,
            highlights = -0.24f,
            shadows = -0.10f,
            warmth = 0.10f,
            tint = 0.02f,
            saturation = 1.06f,
            vibrance = 0.10f,
            clarity = 0.12f,
            vignetteAmount = 0.18f
        ),
        hardware = HardwareRecipe(preferredExtension = ExtensionMode.AUTO, reduceEdgeSharpening = true),
        defaultOpticalFx = OpticalFxState(grain = GrainLevel.OFF, glowEnabled = false, dateStampEnabled = false)
    )

    val VELVIA_50 = CameraPreset(
        id = "velvia_50",
        name = "Velvia 50",
        taglineId = "Warna sangat hidup & dramatis; ideal untuk pemandangan alam & langit.",
        category = PresetCategory.ANALOG,
        grade = ColorGradeParams(
            exposureBias = -0.02f,
            contrast = 1.20f,
            highlights = -0.20f,
            shadows = -0.06f,
            warmth = 0.04f,
            tint = 0.06f,
            saturation = 1.24f,
            vibrance = 0.22f,
            clarity = 0.10f,
            vignetteAmount = 0.14f
        ),
        hardware = HardwareRecipe(preferredExtension = ExtensionMode.AUTO, reduceEdgeSharpening = true),
        defaultOpticalFx = OpticalFxState(grain = GrainLevel.OFF, glowEnabled = false, dateStampEnabled = false)
    )

    val HP5_400_BW = CameraPreset(
        id = "hp5_400_bw",
        name = "HP5 400 (B&W)",
        taglineId = "Hitam putih klasik yang lembut; bagus untuk ekspresi & candid.",
        category = PresetCategory.ANALOG,
        grade = ColorGradeParams(
            exposureBias = 0.02f,
            contrast = 1.08f,
            highlights = -0.18f,
            shadows = 0.14f,
            saturation = 0.0f,
            vibrance = 0.0f,
            clarity = -0.04f,
            grainAmount = GrainLevel.SOFT.shaderAmount,
            vignetteAmount = 0.18f,
            fadeBlack = 0.05f
        ),
        hardware = HardwareRecipe(preferredExtension = ExtensionMode.AUTO, reduceEdgeSharpening = true),
        defaultOpticalFx = OpticalFxState(grain = GrainLevel.SOFT, glowEnabled = false, dateStampEnabled = false)
    )

    val TRIX_400_BW = CameraPreset(
        id = "trix_400_bw",
        name = "Tri-X 400 (B&W)",
        taglineId = "Hitam putih tegas & dramatis; cocok untuk permainan bayangan.",
        category = PresetCategory.ANALOG,
        grade = ColorGradeParams(
            exposureBias = -0.05f,
            contrast = 1.30f,
            highlights = -0.14f,
            shadows = -0.16f,
            saturation = 0.0f,
            vibrance = 0.0f,
            clarity = 0.18f,
            grainAmount = GrainLevel.COARSE.shaderAmount,
            vignetteAmount = 0.26f
        ),
        hardware = HardwareRecipe(preferredExtension = ExtensionMode.AUTO, reduceEdgeSharpening = true),
        defaultOpticalFx = OpticalFxState(grain = GrainLevel.COARSE, glowEnabled = false, dateStampEnabled = false)
    )

    // --- Tab 2: 2000s CCD (5 Digicam & Classic Digital Looks) ---

    val CYBER_2004 = CameraPreset(
        id = "cyber_2004",
        name = "Cyber 2004",
        taglineId = "Vibe kamera digital awal 2000-an; pas untuk hangout bareng teman.",
        category = PresetCategory.CCD_2000S,
        grade = ColorGradeParams(
            exposureBias = 0.04f,
            contrast = 1.08f,
            highlights = -0.08f,
            shadows = 0.12f,
            warmth = -0.10f,
            tint = -0.04f,
            saturation = 1.08f,
            vibrance = 0.10f,
            clarity = 0.04f,
            grainAmount = GrainLevel.SOFT.shaderAmount,
            vignetteAmount = 0.14f
        ),
        hardware = HardwareRecipe(preferredExtension = ExtensionMode.AUTO, reduceEdgeSharpening = true),
        defaultOpticalFx = OpticalFxState(grain = GrainLevel.SOFT, glowEnabled = false, dateStampEnabled = false),
        isDailyPick = true,
        isFavorite = true
    )

    val FINEPIX_CHROME = CameraPreset(
        id = "finepix_chrome",
        name = "FinePix Chrome",
        taglineId = "Warna retro cerah & unik; cocok untuk kafe & objek warna-warni.",
        category = PresetCategory.CCD_2000S,
        grade = ColorGradeParams(
            exposureBias = 0.06f,
            contrast = 1.12f,
            highlights = -0.12f,
            shadows = 0.14f,
            warmth = 0.16f,
            tint = 0.04f,
            saturation = 1.16f,
            vibrance = 0.18f,
            clarity = 0.10f,
            vignetteAmount = 0.10f
        ),
        hardware = HardwareRecipe(preferredExtension = ExtensionMode.AUTO, reduceEdgeSharpening = true),
        defaultOpticalFx = OpticalFxState(grain = GrainLevel.OFF, glowEnabled = false, dateStampEnabled = false)
    )

    val DV_CAM_2001 = CameraPreset(
        id = "dv_cam_2001",
        name = "DV Cam 2001",
        taglineId = "Nuansa rekaman camcorder lama; santai & nostalgik.",
        category = PresetCategory.CCD_2000S,
        grade = ColorGradeParams(
            exposureBias = 0.02f,
            contrast = 1.04f,
            highlights = 0.06f,
            shadows = 0.16f,
            warmth = 0.12f,
            tint = -0.06f,
            saturation = 0.90f,
            vibrance = 0.04f,
            clarity = -0.25f,
            grainAmount = GrainLevel.COARSE.shaderAmount,
            halationAmount = 0.24f,
            vignetteAmount = 0.20f,
            fadeBlack = 0.06f
        ),
        hardware = HardwareRecipe(
            preferredExtension = ExtensionMode.AUTO,
            preferredVideoFps = 30,
            reduceEdgeSharpening = true
        ),
        defaultOpticalFx = OpticalFxState(grain = GrainLevel.COARSE, glowEnabled = true, dateStampEnabled = false)
    )

    val DSLR_CLASSIC = CameraPreset(
        id = "dslr_classic",
        name = "DSLR Classic",
        taglineId = "Warna natural kamera profesional era 2000-an; pas untuk foto portrait.",
        category = PresetCategory.CCD_2000S,
        grade = ColorGradeParams(
            exposureBias = 0.03f,
            contrast = 1.05f,
            highlights = -0.20f,
            shadows = 0.12f,
            warmth = 0.08f,
            tint = 0.04f,
            saturation = 0.98f,
            vibrance = 0.10f,
            clarity = -0.08f,
            vignetteAmount = 0.12f
        ),
        hardware = HardwareRecipe(preferredExtension = ExtensionMode.AUTO, reduceEdgeSharpening = true),
        defaultOpticalFx = OpticalFxState(grain = GrainLevel.OFF, glowEnabled = false, dateStampEnabled = false)
    )

    val PARTY_FLASH = CameraPreset(
        id = "party_flash",
        name = "Party Flash",
        taglineId = "Efek kamera saku dengan flash malam hari (nyalakan flash).",
        category = PresetCategory.CCD_2000S,
        grade = ColorGradeParams(
            exposureBias = 0.06f,
            contrast = 1.16f,
            highlights = -0.10f,
            shadows = -0.08f,
            warmth = -0.04f,
            tint = 0.03f,
            saturation = 1.06f,
            vibrance = 0.08f,
            clarity = 0.08f,
            grainAmount = GrainLevel.SOFT.shaderAmount,
            halationAmount = 0.22f,
            vignetteAmount = 0.24f
        ),
        hardware = HardwareRecipe(preferredExtension = ExtensionMode.AUTO, reduceEdgeSharpening = true),
        defaultOpticalFx = OpticalFxState(grain = GrainLevel.SOFT, glowEnabled = true, dateStampEnabled = false)
    )

    // --- Tab 3: MODERN (5 Clean & Cinematic Looks) ---

    val CINEMA_2383 = CameraPreset(
        id = "cinema_2383",
        name = "Cinema 2383",
        taglineId = "Tampilan ala film layar lebar; warna kulit tetap bersih & natural.",
        category = PresetCategory.MODERN,
        grade = ColorGradeParams(
            exposureBias = -0.05f,
            contrast = 1.14f,
            highlights = -0.28f,
            shadows = 0.10f,
            warmth = -0.08f,
            tint = -0.04f,
            saturation = 0.96f,
            vibrance = 0.12f,
            clarity = 0.02f,
            grainAmount = GrainLevel.SOFT.shaderAmount,
            vignetteAmount = 0.18f,
            fadeBlack = 0.04f
        ),
        hardware = HardwareRecipe(
            preferredExtension = ExtensionMode.AUTO,
            preferredVideoFps = 30,
            reduceEdgeSharpening = true
        ),
        defaultOpticalFx = OpticalFxState(grain = GrainLevel.SOFT, glowEnabled = false, dateStampEnabled = false),
        isDailyPick = true,
        isFavorite = true
    )

    val DOCU_NEUTRAL = CameraPreset(
        id = "docu_neutral",
        name = "Docu Neutral",
        taglineId = "Warna jujur & rapi tanpa berlebihan; cocok untuk travel & makanan.",
        category = PresetCategory.MODERN,
        grade = ColorGradeParams(
            exposureBias = 0.0f,
            contrast = 1.06f,
            highlights = -0.18f,
            shadows = 0.10f,
            warmth = 0.02f,
            saturation = 0.98f,
            vibrance = 0.08f,
            clarity = -0.04f,
            vignetteAmount = 0.08f
        ),
        hardware = HardwareRecipe(preferredExtension = ExtensionMode.AUTO, reduceEdgeSharpening = true),
        defaultOpticalFx = OpticalFxState(grain = GrainLevel.OFF, glowEnabled = false, dateStampEnabled = false),
        isDailyPick = true,
        isFavorite = true
    )

    val EDITORIAL_MATTE = CameraPreset(
        id = "editorial_matte",
        name = "Editorial Matte",
        taglineId = "Lembut ala majalah modern; pas untuk outfit & interior.",
        category = PresetCategory.MODERN,
        grade = ColorGradeParams(
            exposureBias = 0.03f,
            contrast = 0.96f,
            highlights = -0.24f,
            shadows = 0.14f,
            warmth = 0.10f,
            tint = 0.03f,
            saturation = 0.90f,
            vibrance = 0.06f,
            clarity = -0.14f,
            halationAmount = 0.20f,
            vignetteAmount = 0.14f,
            fadeBlack = 0.08f
        ),
        hardware = HardwareRecipe(preferredExtension = ExtensionMode.AUTO, reduceEdgeSharpening = true),
        defaultOpticalFx = OpticalFxState(grain = GrainLevel.OFF, glowEnabled = true, dateStampEnabled = false)
    )

    val NEON_NIGHT = CameraPreset(
        id = "neon_night",
        name = "Neon Night",
        taglineId = "Sentuhan biru-ungu modern untuk suasana kota di malam hari.",
        category = PresetCategory.MODERN,
        grade = ColorGradeParams(
            exposureBias = -0.10f,
            contrast = 1.18f,
            highlights = -0.58f,
            shadows = 0.18f,
            warmth = -0.22f,
            tint = 0.14f,
            saturation = 1.12f,
            vibrance = 0.16f,
            clarity = 0.08f,
            halationAmount = 0.24f,
            vignetteAmount = 0.22f
        ),
        hardware = HardwareRecipe(preferredExtension = ExtensionMode.AUTO, reduceEdgeSharpening = true),
        defaultOpticalFx = OpticalFxState(grain = GrainLevel.OFF, glowEnabled = true, dateStampEnabled = false)
    )

    val LEICA_MONO_BW = CameraPreset(
        id = "leica_mono_bw",
        name = "Leica Mono (B&W)",
        taglineId = "Hitam putih bersih & tajam; cocok untuk arsitektur & minimalis.",
        category = PresetCategory.MODERN,
        grade = ColorGradeParams(
            exposureBias = -0.02f,
            contrast = 1.24f,
            highlights = -0.20f,
            shadows = -0.08f,
            saturation = 0.0f,
            vibrance = 0.0f,
            clarity = 0.25f,
            vignetteAmount = 0.16f
        ),
        hardware = HardwareRecipe(preferredExtension = ExtensionMode.AUTO, reduceEdgeSharpening = true),
        defaultOpticalFx = OpticalFxState(grain = GrainLevel.OFF, glowEnabled = false, dateStampEnabled = false)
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
        val migratedId = LegacyPresetIdMigrator.migrateOrKeep(id)
        return ALL.firstOrNull { it.id == migratedId }
    }
}
