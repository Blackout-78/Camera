package com.blackout.camera.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.camera.core.ImageProxy
import com.blackout.camera.data.NightTuning
import java.io.ByteArrayOutputStream
import kotlin.math.pow
import kotlin.random.Random

/**
 * Night tab looks.
 * - Night: the phone's own night mode (when the phone offers it to apps).
 * - White / Green / Cyan phosphor: night vision. Brightens the dark a lot, averages frames to cut noise,
 *   then shows it like a white (P45) or green (P43) phosphor tube.
 * - Black hot: inverted gray, bright things show black. By brightness, like Thermal.
 * - Thermal style: false color. A phone camera can't see heat, so colors show brightness, not temperature.
 */
enum class Vision(val label: String) { Night("Night"), White("White"), Green("Green"), Cyan("Cyan"), Thermal("Thermal"), BlackHot("Black hot") }

/** Turns camera frames into night vision. Runs on the camera's worker thread. */
class VisionProcessor {
    @Volatile var vision = Vision.White
    /** 0..1 from the Boost slider: higher lifts the shadows more. */
    @Volatile var boost = 0.6f
    /** Average brightness the sensor is getting (0..255), before any boost. Used to lengthen exposure in the dark. */
    @Volatile var rawMean = 128f

    private var acc: FloatArray? = null
    private var bufs = arrayOfNulls<Bitmap>(2)
    private var pixels: IntArray? = null
    private var frameBytes: ByteArray? = null
    private var flip = 0
    private var lo = 0f
    private var hi = 255f
    private var frame = 0
    private val noise = IntArray(4096) { Random.nextInt(-5, 6) }
    private val hist = IntArray(256)
    private val lut = IntArray(256)

    fun reset() { acc = null; frame = 0 }

    /** Returns a ready-to-show, upright bitmap of the frame, or null. */
    fun process(image: ImageProxy): Bitmap? {
        val plane = image.planes[0]
        val fw = image.width; val fh = image.height
        val row = plane.rowStride; val px = plane.pixelStride
        val buf = plane.buffer
        // Pixel binning: every 2x2 group of sensor pixels becomes one, which halves the noise.
        val w = fw / 2; val h = fh / 2
        val n = w * h
        var a = acc
        val fresh = a == null || a.size != n
        if (fresh) { a = FloatArray(n); acc = a }
        a!!
        // Average with earlier frames: the random sensor noise cancels out, the picture stays.
        // Darker scenes average more frames (cleaner, but moving things smear a little).
        val dark = rawMean < 40f
        val keep = if (fresh) 0f else com.blackout.camera.data.NightTuning.keep(vision, dark)
        // Copy the frame once into a plain array: much faster than reading the camera buffer byte by byte.
        buf.rewind()
        val size = buf.remaining()
        var bytes = frameBytes
        if (bytes == null || bytes.size < size) { bytes = ByteArray(size); frameBytes = bytes }
        buf.get(bytes, 0, size)
        buf.rewind()
        java.util.Arrays.fill(hist, 0)
        var sum = 0L
        var i = 0
        for (y in 0 until h) {
            var o1 = 2 * y * row
            var o2 = o1 + row
            for (x in 0 until w) {
                val raw = ((bytes[o1].toInt() and 0xFF) + (bytes[o1 + px].toInt() and 0xFF) +
                    (bytes[o2].toInt() and 0xFF) + (bytes[o2 + px].toInt() and 0xFF)) shr 2
                sum += raw
                val s = a[i] * keep + raw * (1f - keep)
                a[i] = s
                hist[s.toInt().coerceIn(0, 255)]++
                o1 += 2 * px; o2 += 2 * px; i++
            }
        }
        rawMean = sum.toFloat() / n
        // Auto gain: stretch the darkest 1% to black and the brightest 0.5% to full.
        var c = 0; var newLo = 0
        while (newLo < 255 && c + hist[newLo] < n / 100) { c += hist[newLo]; newLo++ }
        c = 0; var newHi = 255
        while (newHi > 0 && c + hist[newHi] < n / 200) { c += hist[newHi]; newHi-- }
        if (newHi - newLo < 6) newHi = (newLo + 6).coerceAtMost(255)
        if (fresh) { lo = newLo.toFloat(); hi = newHi.toFloat() } else { lo += (newLo - lo) * 0.15f; hi += (newHi - hi) * 0.15f }
        buildLut(lo, hi, vision, boost, lut)

        val rot = image.imageInfo.rotationDegrees
        val ow = if (rot == 90 || rot == 270) h else w
        val oh = if (rot == 90 || rot == 270) w else h
        var out = pixels
        if (out == null || out.size != n) { out = IntArray(n); pixels = out }
        val grain = vision != Vision.Thermal && vision != Vision.BlackHot && vision != Vision.Night
        frame++
        val shift = (frame * 977) and 4095
        i = 0
        for (y in 0 until h) {
            for (x in 0 until w) {
                var v = a[i].toInt().coerceIn(0, 255)
                if (grain) v = (v + noise[(i + shift) and 4095]).coerceIn(0, 255)
                val o = when (rot) {
                    90 -> x * ow + (h - 1 - y)
                    180 -> (h - 1 - y) * ow + (w - 1 - x)
                    270 -> (w - 1 - x) * ow + y
                    else -> y * ow + x
                }
                out[o] = lut[v]
                i++
            }
        }
        flip = 1 - flip
        var bmp = bufs[flip]
        if (bmp == null || bmp.width != ow || bmp.height != oh) { bmp = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888); bufs[flip] = bmp }
        bmp!!.setPixels(out, 0, ow, 0, 0, ow, oh)
        return bmp
    }

    companion object {
        /**
         * Blends several pictures to cut noise, then applies the same look as the live view.
         * Returns JPEG bytes, still sideways like the camera's.
         */
        fun photo(jpegs: List<ByteArray>, vision: Vision, boost: Float, quality: Int): ByteArray {
            val jpeg = jpegs.first()
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2048) sample *= 2 // shrinking 2x also cuts noise
            val src = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, BitmapFactory.Options().apply { inSampleSize = sample; inMutable = true })
                ?: return jpeg
            val w = src.width; val h = src.height
            val line = IntArray(w)
            val n = w * h
            fun lumas(b: Bitmap) = ByteArray(n).also { out ->
                for (y in 0 until h) {
                    b.getPixels(line, 0, w, 0, y, w, 1)
                    for (x in 0 until w) out[y * w + x] = luma(line[x]).toByte()
                }
            }
            val first = lumas(src)
            val sum = IntArray(n) { first[it].toInt() and 0xFF }
            var used = 1
            for (other in jpegs.drop(1)) {
                val bmp = BitmapFactory.decodeByteArray(other, 0, other.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: continue
                if (bmp.width == w && bmp.height == h) { NightTuning.blend(sum, first, lumas(bmp)); used++ }
                bmp.recycle()
            }
            val hist = IntArray(256)
            for (i in 0 until n) { sum[i] /= used; hist[sum[i]]++ }
            var c = 0; var lo = 0
            while (lo < 255 && c + hist[lo] < n / 100) { c += hist[lo]; lo++ }
            c = 0; var hi = 255
            while (hi > 0 && c + hist[hi] < n / 200) { c += hist[hi]; hi-- }
            if (hi - lo < 10) hi = (lo + 10).coerceAtMost(255)
            val lut = IntArray(256)
            buildLut(lo.toFloat(), hi.toFloat(), vision, boost, lut)
            val grain = vision != Vision.Thermal && vision != Vision.BlackHot && vision != Vision.Night
            val rnd = Random(System.nanoTime())
            for (y in 0 until h) {
                for (x in 0 until w) {
                    var v = sum[y * w + x]
                    if (grain) v = (v + rnd.nextInt(-4, 5)).coerceIn(0, 255)
                    line[x] = lut[v]
                }
                src.setPixels(line, 0, w, 0, y, w, 1)
            }
            val out = ByteArrayOutputStream()
            src.compress(Bitmap.CompressFormat.JPEG, quality, out)
            src.recycle()
            return out.toByteArray()
        }

        private fun luma(p: Int): Int = ((p shr 16 and 0xFF) * 77 + (p shr 8 and 0xFF) * 150 + (p and 0xFF) * 29) shr 8

        // Ironbow: black, deep purple, magenta, orange, yellow, white.
        private val IRON = arrayOf(
            0f to intArrayOf(0, 0, 0), 0.15f to intArrayOf(30, 0, 110), 0.35f to intArrayOf(150, 0, 155),
            0.55f to intArrayOf(230, 60, 40), 0.75f to intArrayOf(255, 160, 0), 0.9f to intArrayOf(255, 230, 60),
            1f to intArrayOf(255, 255, 235),
        )

        fun buildLut(lo: Float, hi: Float, vision: Vision, boost: Float, lut: IntArray) {
            // More boost = lower gamma = brighter shadows.
            val gamma = if (vision == Vision.Thermal || vision == Vision.BlackHot) 1.1f - boost * 0.5f else 1.0f - boost * 0.6f
            val span = (hi - lo).coerceAtLeast(1f)
            for (x in 0..255) {
                val t = ((x - lo) / span).coerceIn(0f, 1f).pow(gamma)
                lut[x] = when (vision) {
                    Vision.Green -> rgb(t * t * 70, t * 255, t * t * 90 + t * 10)
                    Vision.Thermal -> iron(t)
                    Vision.BlackHot -> ((1f - t) * 255f).let { rgb(it, it, it) }
                    Vision.Cyan -> rgb(t * t * 150 + t * 60 + 4, t * 240 + 6, t * 250 + 5) // cyan-tinted phosphor glow
                    else -> rgb(t * 228 + 4, t * 236 + 4, t * 246 + 9) // white phosphor: cool blue-white
                }
            }
        }

        private fun iron(t: Float): Int {
            for (k in 1 until IRON.size) {
                val (p1, c1) = IRON[k]
                if (t <= p1) {
                    val (p0, c0) = IRON[k - 1]
                    val f = (t - p0) / (p1 - p0)
                    return rgb(c0[0] + (c1[0] - c0[0]) * f, c0[1] + (c1[1] - c0[1]) * f, c0[2] + (c1[2] - c0[2]) * f)
                }
            }
            return rgb(255f, 255f, 235f)
        }

        private fun rgb(r: Float, g: Float, b: Float): Int =
            (0xFF shl 24) or (r.toInt().coerceIn(0, 255) shl 16) or (g.toInt().coerceIn(0, 255) shl 8) or b.toInt().coerceIn(0, 255)
    }
}
