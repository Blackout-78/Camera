package com.blackout.camera.data

import com.blackout.camera.ui.Vision

/** Night vision settings that keep the picture smooth (at least 20 frames a second, little smear). */
object NightTuning {
    /** Exposure per frame, shortest to longest. 50 ms = 20 frames a second; the sensor gain makes up the light. */
    fun levels(maxExposureNs: Long?): List<Long> =
        listOf(33_000_000L, 40_000_000L, 50_000_000L)
            .filter { maxExposureNs == null || it <= maxExposureNs }
            .ifEmpty { listOf(maxExposureNs ?: 33_000_000L) }

    /** How much of the earlier frames stays in each new one. Lower = less smear when things move. */
    fun keep(vision: Vision, dark: Boolean): Float = when {
        vision == Vision.Thermal -> 0.4f
        dark -> 0.5f
        else -> 0.35f
    }
}
