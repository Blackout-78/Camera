package com.blackout.camera.data

import com.blackout.camera.ui.Vision
import com.blackout.camera.ui.VisionProcessor
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Bug: White, Green and Thermal night vision played like slow motion. Each frame was exposed up to
 * 125 ms (8 frames a second) and heavily blended with older frames, so movement lagged and smeared.
 */
class NightTuningTest {
    @Test
    fun everyExposureStepKeepsAtLeast20FramesASecond() {
        val levels = NightTuning.levels(maxExposureNs = 1_000_000_000L)
        assertTrue(levels.isNotEmpty())
        levels.forEach { assertTrue("$it ns is slower than 20 fps", 1e9 / it >= 20.0) }
    }

    @Test
    fun phoneWithShortMaxExposureStillGetsAStep() {
        assertTrue(NightTuning.levels(maxExposureNs = 20_000_000L).single() == 20_000_000L)
    }

    @Test
    fun framesBlendLightlySoMovementDoesNotSmear() {
        Vision.entries.forEach { v ->
            listOf(true, false).forEach { dark -> assertTrue(NightTuning.keep(v, dark) <= 0.5f) }
        }
    }

    @Test
    fun cyanModeHasACyanTint() {
        val lut = IntArray(256)
        VisionProcessor.buildLut(0f, 255f, Vision.Cyan, 0f, lut)
        val mid = lut[128]
        val r = mid shr 16 and 0xFF; val g = mid shr 8 and 0xFF; val b = mid and 0xFF
        assertTrue("green $g and blue $b should both be well above red $r", g - r >= 20 && b - r >= 20)
    }

    @Test
    fun whitePhosphorStaysWhite() {
        val lut = IntArray(256)
        VisionProcessor.buildLut(0f, 255f, Vision.White, 0f, lut)
        val mid = lut[128]
        val r = mid shr 16 and 0xFF; val b = mid and 0xFF
        assertTrue("white should stay close to neutral (red $r, blue $b)", b - r in 0..20)
    }

    private val levels = NightTuning.levels(1_000_000_000L)

    /** Pretend sensor: brightness rises with gain and time, and clips at 255. */
    private fun settle(scene: Double): Pair<NightTuning.Shot, Float> {
        var shot = NightTuning.Shot(3200, 40_000_000L)
        fun mean() = (255.0 * Math.pow(scene * shot.iso * shot.timeNs, 1 / 2.2)).coerceAtMost(255.0).toFloat()
        repeat(15) { shot = NightTuning.next(shot, mean(), 50, 3200, 20_000L, levels) }
        return shot to mean()
    }

    /** Bug: gain was stuck at maximum, so any real light washed the picture out. */
    @Test
    fun brightScenesDoNotWashOut() {
        listOf(1e-10, 1e-9, 1e-8, 1e-7).forEach { scene ->
            val mean = settle(scene).second
            assertTrue("scene $scene ended at brightness $mean", mean in 55f..145f)
        }
    }

    @Test
    fun darkSceneUsesFullGainAndLongestStep() {
        assertTrue(settle(1e-14).first == NightTuning.Shot(3200, levels.last()))
    }

    @Test
    fun blendingAveragesNoiseButSkipsMovement() {
        val first = byteArrayOf(100, 100)
        val sum = intArrayOf(100, 100)
        NightTuning.blend(sum, first, byteArrayOf(120, 200.toByte()))
        assertTrue(sum[0] == 220 && sum[1] == 200)
    }

    @Test
    fun blackHotIsWhiteBackgroundWithBrightThingsBlack() {
        val lut = IntArray(256)
        VisionProcessor.buildLut(0f, 255f, Vision.BlackHot, 0f, lut)
        assertTrue(lut[0] == 0xFFFFFFFF.toInt() && lut[255] == 0xFF000000.toInt())
    }
}
