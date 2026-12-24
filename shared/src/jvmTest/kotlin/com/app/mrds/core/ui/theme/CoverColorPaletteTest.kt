package com.app.mrds.core.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import coil3.asImage
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class CoverColorPaletteTest {
    @Test
    fun jvmSkiaSamplerReturnsExactArgbForPureRedBlueAndGreen() {
        val redArgb = 0xFFFF0000.toInt()
        val blueArgb = 0xFF0000FF.toInt()
        val greenArgb = 0xFF00FF00.toInt()
        val red = solidSkiaImage(r = 255, g = 0, b = 0)
        val blue = solidSkiaImage(r = 0, g = 0, b = 255)
        val green = solidSkiaImage(r = 0, g = 255, b = 0)

        val redPixels = sampleImageArgbPixels(red, maxSide = 4)
        assertTrue(redPixels.isNotEmpty())
        assertTrue(redPixels.all { it == redArgb }, "Expected exact ARGB red, got ${redPixels.first().toUInt().toString(16)}")

        val bluePixels = sampleImageArgbPixels(blue, maxSide = 4)
        assertTrue(bluePixels.all { it == blueArgb }, "Expected exact ARGB blue, got ${bluePixels.first().toUInt().toString(16)}")

        val greenPixels = sampleImageArgbPixels(green, maxSide = 4)
        assertTrue(greenPixels.all { it == greenArgb }, "Expected exact ARGB green, got ${greenPixels.first().toUInt().toString(16)}")
        assertTrue(sampleImageArgbPixels(red, maxSide = 0).isEmpty())
    }

    @Test
    fun seedExtractionSeparatesRedBlueAndKeepsGrayMuted() {
        val redPixels = IntArray(256) { 0xFFC84434.toInt() }
        val bluePixels = IntArray(256) { 0xFF2C62C4.toInt() }
        val grayPixels = IntArray(256) { 0xFF7F7F7F.toInt() }

        val redSeed = assertNotNull(extractCoverSeedColor(redPixels))
        val blueSeed = assertNotNull(extractCoverSeedColor(bluePixels))
        val graySeed = assertNotNull(extractCoverSeedColor(grayPixels))

        assertTrue(redSeed.red > redSeed.blue + 0.25f, "Red seed should lean warm/red: $redSeed")
        assertTrue(blueSeed.blue > blueSeed.red + 0.25f, "Blue seed should lean blue: $blueSeed")
        assertTrue(rgbToHsl(graySeed.red, graySeed.green, graySeed.blue).s < 0.25f, "Gray seed must stay low saturation")

        val redScheme = schemeWithCoverSeed(lightBase(), redSeed, isDark = false)
        val blueScheme = schemeWithCoverSeed(lightBase(), blueSeed, isDark = false)
        assertTrue(redScheme.primary.red > redScheme.primary.blue + 0.2f)
        assertTrue(blueScheme.primary.blue > blueScheme.primary.red + 0.2f)
    }

    @Test
    fun invalidPixelsReturnNullOrMutedFallbackWithoutThrowing() {
        assertEquals(null, extractCoverSeedColor(IntArray(0)))
        assertEquals(null, extractCoverSeedColor(IntArray(32) { 0x00000000 }))
        assertEquals(null, extractCoverSeedColor(IntArray(32) { 0xFF000000.toInt() })) // near-black filtered out
        assertEquals(lightBase().primary, schemeWithCoverSeed(lightBase(), null, isDark = false).primary)
    }

    @Test
    fun thirtyRandomSeedsKeepFourTonalPairsAboveFourPointFiveContrast() {
        val random = Random(20261224)
        for (index in 0 until 30) {
            val seed = hslToColor(
                h = random.nextFloat() * 360f,
                s = 0.3f + random.nextFloat() * 0.6f,
                l = 0.2f + random.nextFloat() * 0.6f,
            )
            for (dark in listOf(false, true)) {
                val base = if (dark) darkBase() else lightBase()
                val scheme = schemeWithCoverSeed(base, seed, isDark = dark)
                val pairs = listOf(
                    Triple("onPrimary/primary", scheme.onPrimary, scheme.primary),
                    Triple("primary/background", scheme.primary, scheme.background),
                    Triple("onPrimaryContainer/primaryContainer", scheme.onPrimaryContainer, scheme.primaryContainer),
                    Triple("primary/primaryContainer", scheme.primary, scheme.primaryContainer),
                )
                for ((label, fg, bg) in pairs) {
                    val ratio = contrast(fg, bg)
                    assertTrue(ratio >= 4.5f, "seed#$index dark=$dark $label ratio=$ratio below 4.5")
                }
            }
        }
    }

    @Test
    fun coverSeedCacheRoundTripsSeedColor() {
        CoverSeedCache.clearForTest()
        val url = "https://example.com/covers/cache-unit.jpg"
        assertEquals(false, CoverSeedCache.isComputed(url))
        val seed = Color(0xFF8C4A32)
        CoverSeedCache.put(url, seed)
        assertEquals(true, CoverSeedCache.isComputed(url))
        val restored = assertNotNull(CoverSeedCache.seedFor(url))
        assertEquals(seed.red, restored.red, 0.01f)
        assertEquals(seed.green, restored.green, 0.01f)
        assertEquals(seed.blue, restored.blue, 0.01f)
        CoverSeedCache.put(url, null)
        assertEquals(true, CoverSeedCache.isComputed(url))
        assertEquals(null, CoverSeedCache.seedFor(url))
        CoverSeedCache.clearForTest()
    }

    private fun solidSkiaImage(r: Int, g: Int, b: Int): coil3.Image {
        val width = 4
        val height = 4
        val info = ImageInfo(width, height, ColorType.RGBA_8888, ColorAlphaType.PREMUL)
        val raw = ByteArray(width * height * 4)
        for (i in 0 until width * height) {
            raw[i * 4] = r.toByte()
            raw[i * 4 + 1] = g.toByte()
            raw[i * 4 + 2] = b.toByte()
            raw[i * 4 + 3] = 255.toByte()
        }
        val bitmap = Bitmap()
        check(bitmap.installPixels(info, raw, info.minRowBytes))
        return bitmap.asImage()
    }

    private fun lightBase() = lightColorScheme(background = Color(0xFFFAF9F6))

    private fun darkBase() = darkColorScheme(background = Color(0xFF121615))

    private fun contrast(foreground: Color, background: Color): Float {
        val l1 = foreground.luminance()
        val l2 = background.luminance()
        return (maxOf(l1, l2) + 0.05f) / (minOf(l1, l2) + 0.05f)
    }
}
