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
}
