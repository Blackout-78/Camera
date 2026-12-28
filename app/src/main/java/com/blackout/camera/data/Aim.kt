package com.blackout.camera.data

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.math.tan

/** Level and distance math. Gravity (gx, gy, gz) is the phone sensor's "up": held upright it is (0, 9.8, 0). */
object Aim {
    /** Left/right tilt in degrees, measured from the nearest quarter turn so sideways photos level too. */
    fun roll(gx: Float, gy: Float): Float {
        val a = Math.toDegrees(atan2(gx.toDouble(), gy.toDouble())).toFloat()
        return a - (a / 90f).roundToInt() * 90f
    }

    /** Forward/back tilt in degrees. 0 = phone upright, positive = camera looking down. */
    fun pitch(gx: Float, gy: Float, gz: Float): Float =
        Math.toDegrees(atan2(gz.toDouble(), sqrt((gx * gx + gy * gy).toDouble()))).toFloat()

    fun isLevel(roll: Float, pitch: Float) = abs(roll) <= 1f && abs(pitch) <= 1f

    /**
     * Distance along flat ground to the tapped spot. dx/dy: tap position from the screen center in pixels
     * (right, down). focal: lens focal length in screen pixels. Null when the spot is not below the horizon.
     */
    fun groundDistance(gx: Float, gy: Float, gz: Float, dx: Float, dy: Float, focal: Float, height: Float): Float? {
        val g = sqrt(gx * gx + gy * gy + gz * gz)
        if (g == 0f || focal <= 0f) return null
        val x = dx / focal; val y = -dy / focal; val z = -1f
        val up = (x * gx + y * gy + z * gz) / (g * sqrt(x * x + y * y + z * z))
        val down = -asin(up.coerceIn(-1f, 1f))
        if (down < 0.0087f) return null // under half a degree: too close to the horizon to mean anything
        return height / tan(down)
    }

    /** Distance to something of known height from where its top and bottom appear on screen. */
    fun sizeDistance(x1: Float, y1: Float, x2: Float, y2: Float, focal: Float, size: Float): Float? {
        // Coordinates are from the screen center, in pixels.
        val dot = x1 * x2 + y1 * y2 + focal * focal
        val len = sqrt((x1 * x1 + y1 * y1 + focal * focal) * (x2 * x2 + y2 * y2 + focal * focal))
        val angle = kotlin.math.acos((dot / len).coerceIn(-1f, 1f))
        if (angle < 0.001f) return null
        return size / (2 * tan(angle / 2))
    }

    /** The converter on the "Learn distance" page: meters in, feet, yards and miles out. */
    fun convert(meters: Float): String {
        fun n(v: Float) = if (v >= 10f) v.roundToInt().toString() else "%.1f".format(java.util.Locale.US, v)
        return "= ${n(meters * 3.28084f)} ft · ${n(meters * 1.09361f)} yd · ${"%.3f".format(java.util.Locale.US, meters / 1609.344f)} mi"
    }

    fun label(meters: Float): String = when {
        meters >= 1000f -> "about %.1f km".format(java.util.Locale.US, meters / 1000f)
        meters >= 10f -> "about ${meters.roundToInt()} m"
        else -> "about %.1f m".format(java.util.Locale.US, meters)
    }
}
