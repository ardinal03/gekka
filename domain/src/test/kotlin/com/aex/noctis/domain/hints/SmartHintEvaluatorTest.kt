package com.aex.noctis.domain.hints

import com.aex.noctis.domain.model.LensType
import com.aex.noctis.domain.model.SceneMetrics
import com.aex.noctis.domain.model.SmartHintAction
import com.aex.noctis.domain.preset.BuiltInPresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SmartHintEvaluatorTest {

    private val s25UltraLenses = setOf(
        LensType.ULTRAWIDE,
        LensType.WIDE,
        LensType.CROP_2X,
        LensType.TELE_3X,
        LensType.PERISCOPE_5X,
        LensType.ZOOM_10X,
        LensType.FRONT
    )

    @Test
    fun `applies dwell debounce and cooldown before emitting low-light hint`() {
        val evaluator = SmartHintEvaluator(dwellMs = 1_500L, cooldownMs = 8_000L)
        val darkScene = SceneMetrics(iso = 2400, aeBrightness = 0.15f)

        assertNull(evaluator.evaluate(darkScene, BuiltInPresets.LEICA_NATURAL, s25UltraLenses, nowMs = 1_000L))
        assertNull(evaluator.evaluate(darkScene, BuiltInPresets.LEICA_NATURAL, s25UltraLenses, nowMs = 2_000L))

        val hint = evaluator.evaluate(darkScene, BuiltInPresets.LEICA_NATURAL, s25UltraLenses, nowMs = 2_500L)
        assertNotNull(hint)
        assertEquals(SmartHintAction.ApplyPreset(BuiltInPresets.KYOTO_NIGHT.id), hint?.action)

        // Cooldown blocks immediate re-emission
        assertNull(evaluator.evaluate(darkScene, BuiltInPresets.LEICA_NATURAL, s25UltraLenses, nowMs = 5_000L))
    }

    @Test
    fun `adapts portrait hint based on whether device has 3x telephoto lens`() {
        val portraitScene = SceneMetrics(faceCount = 1, largestFaceAreaRatio = 0.14f, activeLens = LensType.WIDE)

        val evalUltra = SmartHintEvaluator(dwellMs = 1_000L)
        evalUltra.evaluate(portraitScene, BuiltInPresets.LEICA_NATURAL, s25UltraLenses, nowMs = 0L)
        val ultraHint = evalUltra.evaluate(portraitScene, BuiltInPresets.LEICA_NATURAL, s25UltraLenses, nowMs = 1_000L)
        assertEquals(
            SmartHintAction.SwitchLensAndPreset(LensType.TELE_3X, BuiltInPresets.SOFT_PORTRAIT.id),
            ultraHint?.action
        )

        val flipLenses = setOf(LensType.ULTRAWIDE, LensType.WIDE, LensType.FRONT)
        val evalFlip = SmartHintEvaluator(dwellMs = 1_000L)
        evalFlip.evaluate(portraitScene, BuiltInPresets.LEICA_NATURAL, flipLenses, nowMs = 0L)
        val flipHint = evalFlip.evaluate(portraitScene, BuiltInPresets.LEICA_NATURAL, flipLenses, nowMs = 1_000L)
        assertEquals(SmartHintAction.ApplyPreset(BuiltInPresets.SOFT_PORTRAIT.id), flipHint?.action)
    }

    @Test
    fun `prioritizes concert 5x hint over general low light and respects dismiss`() {
        val evaluator = SmartHintEvaluator(dwellMs = 1_000L, cooldownMs = 5_000L)
        val concertScene = SceneMetrics(iso = 3200, currentZoomRatio = 5.0f, activeLens = LensType.PERISCOPE_5X)

        evaluator.evaluate(concertScene, BuiltInPresets.LEICA_NATURAL, s25UltraLenses, nowMs = 0L)
        val hint = evaluator.evaluate(concertScene, BuiltInPresets.LEICA_NATURAL, s25UltraLenses, nowMs = 1_000L)
        assertEquals(SmartHintAction.ApplyPreset(BuiltInPresets.CONCERT_STAGE.id), hint?.action)

        evaluator.dismiss(hint!!.id, nowMs = 1_500L)
        evaluator.evaluate(concertScene, BuiltInPresets.LEICA_NATURAL, s25UltraLenses, nowMs = 10_000L)
        assertNull(evaluator.evaluate(concertScene, BuiltInPresets.LEICA_NATURAL, s25UltraLenses, nowMs = 12_000L))
    }

    @Test
    fun `suggests 0_6x macro when subject is very close on 1x lens`() {
        val evaluator = SmartHintEvaluator(dwellMs = 1_000L)
        val macroScene = SceneMetrics(focusDistanceDiopters = 8.5f, activeLens = LensType.WIDE)

        evaluator.evaluate(macroScene, BuiltInPresets.LEICA_NATURAL, s25UltraLenses, nowMs = 0L)
        val hint = evaluator.evaluate(macroScene, BuiltInPresets.LEICA_NATURAL, s25UltraLenses, nowMs = 1_000L)
        assertEquals(SmartHintAction.SwitchLens(LensType.ULTRAWIDE), hint?.action)
    }
}
