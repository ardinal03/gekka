package com.aex.noctis.domain.preset

import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.domain.model.ColorGradeParams
import com.aex.noctis.domain.model.ExtensionMode
import com.aex.noctis.domain.model.HardwareRecipe
import com.aex.noctis.domain.model.LensType
import com.aex.noctis.domain.model.PresetCategory

/**
 * Curated initial 12 Noctis presets calibrated for Galaxy S25 Ultra & Galaxy Flagships.
 * Names use aesthetic English; taglines use clear, jargon-free Indonesian.
 */
object BuiltInPresets {

    val LEICA_NATURAL = CameraPreset(
        id = "leica_natural",
        name = "Leica Natural",
        taglineId = "Warna asli & tajam pas, anti lebay",
        category = PresetCategory.NATURAL,
        grade = ColorGradeParams(
            exposureBias = -0.05f,
            contrast = 1.08f,
            highlights = -0.20f,
            shadows = 0.08f,
            warmth = 0.04f,
            saturation = 0.96f,
            vibrance = 0.06f,
            clarity = -0.08f,
            vignetteAmount = 0.12f
        ),
        hardware = HardwareRecipe(
            preferredExtension = ExtensionMode.AUTO,
            reduceEdgeSharpening = true
        ),
        isFavorite = true
    )

    val CLEAN_DAYLIGHT = CameraPreset(
        id = "clean_daylight",
        name = "Clean Daylight",
        taglineId = "Cerah bersih untuk harian",
        category = PresetCategory.NATURAL,
        grade = ColorGradeParams(
            exposureBias = 0.08f,
            contrast = 1.04f,
            highlights = -0.15f,
            shadows = 0.18f,
            warmth = 0.02f,
            saturation = 1.04f,
            vibrance = 0.12f,
            clarity = 0.05f
        ),
        hardware = HardwareRecipe(
            preferredExtension = ExtensionMode.HDR,
            reduceEdgeSharpening = true
        )
    )

    val SOFT_PORTRAIT = CameraPreset(
        id = "soft_portrait",
        name = "Soft Portrait",
        taglineId = "Kulit halus natural, bokeh cakep",
        category = PresetCategory.PORTRAIT,
        grade = ColorGradeParams(
            exposureBias = 0.06f,
            contrast = 0.96f,
            highlights = -0.18f,
            shadows = 0.15f,
            warmth = 0.10f,
            tint = 0.05f,
            saturation = 0.98f,
            vibrance = 0.10f,
            clarity = -0.18f,
            vignetteAmount = 0.10f
        ),
        hardware = HardwareRecipe(
            preferredLens = LensType.TELE_3X,
            preferredExtension = ExtensionMode.BOKEH,
            reduceEdgeSharpening = true
        ),
        isFavorite = true
    )

    val GOLDEN_PORTRAIT = CameraPreset(
        id = "golden_skin",
        name = "Golden Portrait",
        taglineId = "Hangat estetik buat foto orang & selfie",
        category = PresetCategory.PORTRAIT,
        grade = ColorGradeParams(
            exposureBias = 0.05f,
            contrast = 1.02f,
            highlights = -0.12f,
            shadows = 0.12f,
            warmth = 0.24f,
            tint = 0.08f,
            saturation = 1.02f,
            vibrance = 0.12f,
            clarity = -0.14f,
            halationAmount = 0.10f,
            vignetteAmount = 0.14f
        ),
        hardware = HardwareRecipe(
            preferredExtension = ExtensionMode.BOKEH,
            reduceEdgeSharpening = true
        )
    )

    val PORTRA_WARM = CameraPreset(
        id = "portra_warm",
        name = "Portra Warm",
        taglineId = "Tone film analog lembut & hangat",
        category = PresetCategory.FILM,
        grade = ColorGradeParams(
            exposureBias = 0.04f,
            contrast = 0.95f,
            highlights = -0.22f,
            shadows = 0.16f,
            warmth = 0.22f,
            tint = 0.06f,
            saturation = 0.94f,
            vibrance = 0.08f,
            clarity = -0.12f,
            grainAmount = 0.08f,
            halationAmount = 0.08f,
            vignetteAmount = 0.12f,
            fadeBlack = 0.05f
        ),
        hardware = HardwareRecipe(
            preferredExtension = ExtensionMode.AUTO,
            reduceEdgeSharpening = true
        ),
        isFavorite = true
    )

    val FUJI_CLASSIC = CameraPreset(
        id = "fuji_classic",
        name = "Fuji Classic",
        taglineId = "Nuansa film Jepang, hijau & biru khas",
        category = PresetCategory.FILM,
        grade = ColorGradeParams(
            exposureBias = -0.04f,
            contrast = 1.12f,
            highlights = -0.18f,
            shadows = -0.06f,
            warmth = -0.08f,
            tint = -0.05f,
            saturation = 0.90f,
            vibrance = 0.14f,
            clarity = 0.06f,
            grainAmount = 0.09f,
            vignetteAmount = 0.16f,
            fadeBlack = 0.03f
        ),
        hardware = HardwareRecipe(
            preferredExtension = ExtensionMode.AUTO,
            reduceEdgeSharpening = true
        )
    )

    val KYOTO_NIGHT = CameraPreset(
        id = "kyoto_night",
        name = "Kyoto Night",
        taglineId = "Malam sinematik, lampu kota rapi",
        category = PresetCategory.NIGHT,
        grade = ColorGradeParams(
            exposureBias = -0.10f,
            contrast = 1.15f,
            highlights = -0.55f,
            shadows = 0.20f,
            warmth = -0.14f,
            tint = 0.06f,
            saturation = 1.06f,
            vibrance = 0.12f,
            clarity = 0.04f,
            grainAmount = 0.06f,
            halationAmount = 0.24f,
            vignetteAmount = 0.22f
        ),
        hardware = HardwareRecipe(
            preferredExtension = ExtensionMode.NIGHT,
            cameraEvOffset = -1,
            reduceEdgeSharpening = true
        ),
        isFavorite = true
    )

    val CONCERT_STAGE = CameraPreset(
        id = "concert_5x",
        name = "Concert Stage",
        taglineId = "Zoom panggung 5x, lampu nggak silau",
        category = PresetCategory.NIGHT,
        grade = ColorGradeParams(
            exposureBias = -0.18f,
            contrast = 1.16f,
            highlights = -0.65f,
            shadows = 0.16f,
            warmth = -0.05f,
            saturation = 1.05f,
            vibrance = 0.10f,
            clarity = 0.14f,
            halationAmount = 0.14f,
            vignetteAmount = 0.18f
        ),
        hardware = HardwareRecipe(
            preferredLens = LensType.PERISCOPE_5X,
            preferredExtension = ExtensionMode.NIGHT,
            cameraEvOffset = -1,
            reduceEdgeSharpening = true
        )
    )

    val MOODY_CAFE = CameraPreset(
        id = "cafe_moody",
        name = "Moody Cafe",
        taglineId = "Estetik ruangan redup & kopi",
        category = PresetCategory.NIGHT,
        grade = ColorGradeParams(
            exposureBias = -0.12f,
            contrast = 1.10f,
            highlights = -0.30f,
            shadows = -0.10f,
            warmth = 0.26f,
            tint = 0.04f,
            saturation = 0.92f,
            vibrance = 0.06f,
            clarity = -0.05f,
            grainAmount = 0.07f,
            vignetteAmount = 0.24f,
            fadeBlack = 0.06f
        ),
        hardware = HardwareRecipe(
            preferredExtension = ExtensionMode.NIGHT,
            reduceEdgeSharpening = true
        )
    )

    val FOOD_POP = CameraPreset(
        id = "food_pop",
        name = "Food Pop",
        taglineId = "Warna makanan segar & menggugah",
        category = PresetCategory.TRAVEL_FOOD,
        grade = ColorGradeParams(
            exposureBias = 0.08f,
            contrast = 1.08f,
            highlights = -0.10f,
            shadows = 0.18f,
            warmth = 0.18f,
            tint = 0.03f,
            saturation = 1.14f,
            vibrance = 0.20f,
            clarity = 0.18f,
            vignetteAmount = 0.08f
        ),
        hardware = HardwareRecipe(
            preferredExtension = ExtensionMode.AUTO,
            reduceEdgeSharpening = true
        )
    )

    val CINEMA_TEAL = CameraPreset(
        id = "cinema_teal",
        name = "Cinema Teal",
        taglineId = "Langsung sinematik buat video & foto",
        category = PresetCategory.VIDEO,
        grade = ColorGradeParams(
            exposureBias = -0.06f,
            contrast = 1.14f,
            highlights = -0.28f,
            shadows = 0.10f,
            warmth = -0.12f,
            tint = -0.06f,
            saturation = 0.96f,
            vibrance = 0.12f,
            clarity = 0.02f,
            grainAmount = 0.05f,
            halationAmount = 0.16f,
            vignetteAmount = 0.20f,
            fadeBlack = 0.04f
        ),
        hardware = HardwareRecipe(
            preferredExtension = ExtensionMode.AUTO,
            preferredVideoFps = 30,
            reduceEdgeSharpening = true
        ),
        isFavorite = true
    )

    val NOIR_BW = CameraPreset(
        id = "noir_bw",
        name = "Noir B&W",
        taglineId = "Hitam-putih dramatis ala street photo",
        category = PresetCategory.BW,
        grade = ColorGradeParams(
            exposureBias = -0.05f,
            contrast = 1.28f,
            highlights = -0.15f,
            shadows = -0.14f,
            saturation = 0.0f,
            vibrance = 0.0f,
            clarity = 0.16f,
            grainAmount = 0.12f,
            vignetteAmount = 0.26f
        ),
        hardware = HardwareRecipe(
            preferredExtension = ExtensionMode.AUTO,
            reduceEdgeSharpening = true
        )
    )

    val ALL: List<CameraPreset> = listOf(
        LEICA_NATURAL,
        CLEAN_DAYLIGHT,
        SOFT_PORTRAIT,
        GOLDEN_PORTRAIT,
        PORTRA_WARM,
        FUJI_CLASSIC,
        KYOTO_NIGHT,
        CONCERT_STAGE,
        MOODY_CAFE,
        FOOD_POP,
        CINEMA_TEAL,
        NOIR_BW
    )

    fun findById(id: String): CameraPreset? = ALL.firstOrNull { it.id == id }
}
