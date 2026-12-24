package com.app.mrds.core.ui.theme

import coil3.Image

/** Samples up to maxSide x maxSide grid points and returns platform-independent 0xAARRGGBB ints. */
internal expect fun sampleImageArgbPixels(image: Image, maxSide: Int = 64): IntArray
