package com.app.mrds.core.ui.theme

import coil3.Image
import coil3.toBitmap

internal actual fun sampleImageArgbPixels(image: Image, maxSide: Int): IntArray {
    if (maxSide <= 0) return IntArray(0)
    val bitmap = image.toBitmap()
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 0 || h <= 0) return IntArray(0)
    val cols = minOf(maxSide, w)
    val rows = minOf(maxSide, h)
    // Skiko Bitmap.getColor(x, y) converts native color type and returns packed 0xAARRGGBB (verified on JVM).
    return IntArray(cols * rows) { index ->
        val x = (index % cols) * w / cols
        val y = (index / cols) * h / rows
        bitmap.getColor(x, y)
    }
}
