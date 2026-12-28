package com.blackout.camera.data

import com.blackout.camera.ui.Vision
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/** Night vision settings that keep the picture smooth (at least 20 frames a second, little smear). */
object NightTuning {
    /** Exposure per frame, shortest to longest. 50 ms = 20 frames a second; the sensor gain makes up the light. */
    fun levels(maxExposureNs: Long?): List<Long> =
        listOf(33_000_000L, 40_000_000L, 50_000_000L)
            .filter { maxExposureNs == null || it <= maxExposureNs }
            .ifEmpty { listOf(maxExposureNs ?: 33_000_000L) }

    /** Sensor gain and exposure time for one frame. */
    data class Shot(val iso: Int, val timeNs: Long)

    /**
     * Next gain and time, from how bright the last frames were (0..255). Too bright: less gain, then
     * a shorter exposure. Too dark: more gain first, then a longer exposure (never under 20 fps).
     */
    fun next(cur: Shot, mean: Float, isoMin: Int, isoMax: Int, minExposureNs: Long, levels: List<Long>): Shot {
        val factor = when {
            mean >= 230f -> 0.25 // blown out: the real brightness is unknown, so come down fast
            mean in 60f..140f -> return cur
            else -> (100.0 / mean.coerceAtLeast(4f)).pow(2).coerceIn(0.4, 2.5)
        }
        val base = levels.first()
        val light = cur.iso.toDouble() * cur.timeNs * factor
        return when {
            light < isoMin.toDouble() * base -> Shot(isoMin, (light / isoMin).toLong().coerceIn(minOf(minExposureNs, base), base))
            light <= isoMax.toDouble() * base -> Shot((light / base).roundToInt().coerceIn(isoMin, isoMax), base)
            else -> Shot(isoMax, (light / isoMax).toLong().coerceIn(base, levels.last()))
        }
    }

    /** How many pictures are blended into one saved night vision photo. */
    const val PHOTO_FRAMES = 4

    /**
     * Adds one picture's brightness into [sum]. Where it differs a lot from the first picture something
     * moved, so the first picture's value is used there to avoid ghosts.
     */
    fun blend(sum: IntArray, first: ByteArray, frame: ByteArray) {
        for (i in sum.indices) {
            val a = first[i].toInt() and 0xFF
            val b = frame[i].toInt() and 0xFF
            sum[i] += if (abs(a - b) > 48) a else b
        }
    }

    /** How much of the earlier frames stays in each new one. Lower = less smear when things move. */
    fun keep(vision: Vision, dark: Boolean): Float = when {
        vision == Vision.Thermal || vision == Vision.BlackHot -> 0.4f
        dark -> 0.5f
        else -> 0.35f
    }
}
