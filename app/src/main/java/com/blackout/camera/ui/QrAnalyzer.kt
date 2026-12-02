package com.blackout.camera.ui

import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy

/** Reads QR codes from the camera picture, on the phone only. */
class QrAnalyzer(private val onFound: (String) -> Unit) : ImageAnalysis.Analyzer {
    private var last = 0L

    override fun analyze(image: ImageProxy) {
        try {
            val now = System.currentTimeMillis()
            if (now - last < 250) return
            last = now
            val plane = image.planes[0]
            val buf = plane.buffer
            val data = ByteArray(buf.remaining()).also { buf.get(it) }
            // Own offline reader only (rowStride-aware copy): no third-party code.
            val w = image.width
            val h = image.height
            val stride = plane.rowStride
            val lum = if (stride == w) data else ByteArray(w * h).also { out ->
                for (y in 0 until h) System.arraycopy(data, y * stride, out, y * w, w)
            }
            val own = runCatching { QrDecoder.decode(lum, w, h) }.getOrNull()
            if (own != null) { onFound(own); return }
        } finally {
            image.close()
        }
    }
}
