package com.blackout.camera.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.net.Uri
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/** Black bars over a photo. The bars are burned into the pixels and the saved file replaces the original. */
object Redact {
    /** [full] is the real photo. [preview] is the same picture, small enough to show on screen. */
    class Loaded(val full: Bitmap, val preview: Bitmap)

    fun load(context: Context, uri: Uri): Loaded {
        // The decoder applies the photo's rotation, so what you see is what gets saved.
        val full = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, _, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            d.isMutableRequired = true
        }
        val s = minOf(1f, 2048f / maxOf(full.width, full.height))
        val preview = if (s < 1f) Bitmap.createScaledBitmap(full, (full.width * s).roundToInt(), (full.height * s).roundToInt(), true) else full
        return Loaded(full, preview)
    }

    /** Paints solid black over the bars. Nothing underneath survives. */
    fun burn(bitmap: Bitmap, bars: List<Bar>) {
        val canvas = Canvas(bitmap)
        val paint = Paint().apply { color = Color.BLACK; style = Paint.Style.FILL; isAntiAlias = false }
        RedactMath.toPixels(bars, bitmap.width, bitmap.height).forEach {
            canvas.drawRect(it.l.toFloat(), it.t.toFloat(), it.r.toFloat(), it.b.toFloat(), paint)
        }
    }

    /** Writes the burned photo over the original file. Returns anything the check afterwards still finds in it. */
    fun replace(context: Context, uri: Uri, bitmap: Bitmap): List<String> {
        val out = ByteArrayOutputStream()
        check(bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)) { "Couldn't make the picture" }
        val raw = out.toByteArray()
        val bytes = Deep.strip(raw) ?: raw
        val resolver = context.contentResolver
        val before = resolver.openInputStream(uri)!!.use { it.readBytes() }
        try {
            resolver.openOutputStream(uri, "wt")!!.use { it.write(bytes) }
        } catch (e: Exception) {
            // Put the original back if the write broke halfway.
            runCatching { resolver.openOutputStream(uri, "wt")!!.use { it.write(before) } }
            throw e
        }
        val saved = resolver.openInputStream(uri)!!.use { it.readBytes() }
        val found = mutableListOf<String>()
        if (!saved.contentEquals(bytes)) found += "saved file differs"
        Deep.scan(saved, "image/jpeg").forEach { found += it.title }
        return found
    }
}
