package com.app.mrds.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Pure HSL values: hue in degrees [0, 360), saturation/lightness in [0, 1]. */
internal data class Hsl(val h: Float, val s: Float, val l: Float)

internal fun rgbToHsl(r: Float, g: Float, b: Float): Hsl {
    val maxC = max(r, max(g, b))
    val minC = min(r, min(g, b))
    val delta = maxC - minC
    val l = (maxC + minC) / 2f
    val s = if (delta == 0f) 0f else delta / (1f - abs(2f * l - 1f)).coerceAtLeast(1e-5f)
    val rawH = when {
        delta == 0f -> 0f
        maxC == r -> 60f * (((g - b) / delta) % 6f)
        maxC == g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }
    return Hsl(((rawH % 360f) + 360f) % 360f, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
}

internal fun hslToColor(h: Float, s: Float, l: Float): Color {
    val hue = ((h % 360f) + 360f) % 360f
    val sat = s.coerceIn(0f, 1f)
    val light = l.coerceIn(0f, 1f)
    val c = (1f - abs(2f * light - 1f)) * sat
    val x = c * (1f - abs(((hue / 60f) % 2f) - 1f))
    val m = light - c / 2f
    val (r1, g1, b1) = when {
        hue < 60f -> Triple(c, x, 0f)
        hue < 120f -> Triple(x, c, 0f)
        hue < 180f -> Triple(0f, c, x)
        hue < 240f -> Triple(0f, x, c)
        hue < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(
        red = (r1 + m).coerceIn(0f, 1f),
        green = (g1 + m).coerceIn(0f, 1f),
        blue = (b1 + m).coerceIn(0f, 1f),
        alpha = 1f,
    )
}

internal fun argbToColor(argb: Int): Color = Color(
    red = ((argb shr 16) and 0xFF) / 255f,
    green = ((argb shr 8) and 0xFF) / 255f,
    blue = (argb and 0xFF) / 255f,
    alpha = ((argb ushr 24) and 0xFF) / 255f,
)

private fun Color.toHsl(): Hsl = rgbToHsl(red, green, blue)

/** Pure WCAG relative luminance. */
private fun relativeLuminance(color: Color): Float {
    fun channel(v: Float): Float =
        if (v <= 0.04045f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)
    return 0.2126f * channel(color.red) + 0.7152f * channel(color.green) + 0.0722f * channel(color.blue)
}

internal fun coverContrastRatio(foreground: Color, background: Color): Float {
    val l1 = relativeLuminance(foreground)
    val l2 = relativeLuminance(background)
    val lighter = max(l1, l2)
    val darker = min(l1, l2)
    return (lighter + 0.05f) / (darker + 0.05f)
}

/** Adjusts only foreground lightness (and mild desaturation near limits) until contrast reaches minRatio. */
internal fun ensureContrast(
    foreground: Color,
    background: Color,
    minRatio: Float = 4.5f,
): Color {
    if (coverContrastRatio(foreground, background) >= minRatio) return foreground
    val hsl = foreground.toHsl()
    val firstDirection = if (relativeLuminance(background) < 0.35f) 1 else -1
    var best = foreground
    var bestRatio = coverContrastRatio(foreground, background)
    for (direction in listOf(firstDirection, -firstDirection)) {
        for (step in 1..70) {
            val nextL = (hsl.l + direction * step * 0.014f).coerceIn(0f, 1f)
            val nextS = (hsl.s * (1f - step * 0.004f)).coerceIn(0f, 1f)
            val candidate = hslToColor(hsl.h, nextS, nextL)
            val ratio = coverContrastRatio(candidate, background)
            if (ratio > bestRatio) {
                bestRatio = ratio
                best = candidate
            }
            if (ratio >= minRatio) return candidate
            if (nextL == 0f || nextL == 1f) break
        }
    }
    return best
}

private fun ensureContrastOnTwo(
    foreground: Color,
    firstBg: Color,
    secondBg: Color,
    direction: Int,
    minRatio: Float = 4.5f,
): Color {
    val hsl = foreground.toHsl()
    for (step in 0..80) {
        val nextL = (hsl.l + direction * step * 0.012f).coerceIn(0f, 1f)
        val candidate = hslToColor(hsl.h, hsl.s, nextL)
        if (coverContrastRatio(candidate, firstBg) >= minRatio &&
            coverContrastRatio(candidate, secondBg) >= minRatio
        ) {
            return candidate
        }
        if (nextL == 0f || nextL == 1f) break
    }
    return hslToColor(hsl.h, hsl.s, if (direction > 0) 1f else 0f)
}

/**
 * Extracts a calm accent seed from sampled ARGB pixels using 24 hue buckets (15° each),
 * saturation-weighted circular mean hue and a muted neutral fallback for near-grayscale images.
 */
internal fun extractCoverSeedColor(argb: IntArray): Color? {
    if (argb.isEmpty()) return null
    data class Bucket(
        var weight: Float = 0f,
        var cosSum: Double = 0.0,
        var sinSum: Double = 0.0,
        var satWeighted: Float = 0f,
        var lightWeighted: Float = 0f,
    )

    val buckets = Array(24) { Bucket() }
    var validCount = 0
    var chromaticCount = 0
    var neutralWarmth = 0f

    for (pixel in argb) {
        val alpha = (pixel ushr 24) and 0xFF
        if (alpha < 190) continue
        val r = ((pixel shr 16) and 0xFF) / 255f
        val g = ((pixel shr 8) and 0xFF) / 255f
        val b = (pixel and 0xFF) / 255f
        val hsl = rgbToHsl(r, g, b)
        if (hsl.l < 0.07f || hsl.l > 0.93f) continue
        validCount++
        if (hsl.s < 0.10f) {
            neutralWarmth += (r - b)
            continue
        }
        chromaticCount++
        val weight = hsl.s
        val bucketIndex = ((hsl.h / 15f).toInt().floorMod(24))
        val bucket = buckets[bucketIndex]
        val rad = hsl.h * PI / 180.0
        bucket.weight += weight
        bucket.cosSum += cos(rad) * weight
        bucket.sinSum += sin(rad) * weight
        bucket.satWeighted += hsl.s * weight
        bucket.lightWeighted += hsl.l * weight
    }

    if (validCount == 0) return null
    val topBucket = buckets.maxByOrNull { it.weight }
    val tooFewChromatic = chromaticCount < maxOf(4, (validCount * 0.12f).roundToInt())
    if (topBucket == null || topBucket.weight <= 0f || tooFewChromatic ||
        topBucket.weight < validCount * 0.05f
    ) {
        // Near-neutral photo: a quiet cool slate or warm taupe accent instead of random saturated hue.
        val warm = neutralWarmth >= 0f
        return hslToColor(h = if (warm) 34f else 218f, s = 0.18f, l = 0.34f)
    }

    val rawHue = (atan2(topBucket.sinSum, topBucket.cosSum) * 180.0 / PI).toFloat()
    val meanHue = ((rawHue % 360f) + 360f) % 360f
    val meanS = (topBucket.satWeighted / topBucket.weight).coerceIn(0.35f, 0.65f)
    val meanL = (topBucket.lightWeighted / topBucket.weight).coerceIn(0.30f, 0.65f)
    return hslToColor(meanHue, meanS, meanL)
}

private fun Int.floorMod(other: Int): Int = ((this % other) + other) % other

/**
 * Applies cover-derived accent roles on top of an existing scheme while leaving all surfaces and ink untouched.
 * Four pairs are contrast-guarded: onPrimary/primary, primary/background, onPrimaryContainer/primaryContainer,
 * and primary/primaryContainer.
 */
internal fun schemeWithCoverSeed(
    base: ColorScheme,
    seed: Color?,
    isDark: Boolean,
): ColorScheme {
    if (seed == null) return base
    val seedHsl = seed.toHsl()
    val h = seedHsl.h
    val s = if (seedHsl.s < 0.24f) {
        seedHsl.s.coerceIn(0.12f, 0.24f)
    } else {
        seedHsl.s.coerceIn(0.35f, 0.65f)
    }
    val bg = base.background

    val containerS = (s * 0.55f).coerceIn(0.14f, 0.45f)
    val primaryContainer = hslToColor(h, containerS, if (isDark) 0.21f else 0.91f)
    val primaryCandidate = hslToColor(h, s, if (isDark) 0.80f else 0.34f)
    val primary = ensureContrastOnTwo(
        foreground = primaryCandidate,
        firstBg = bg,
        secondBg = primaryContainer,
        direction = if (isDark) 1 else -1,
    )

    val whiteOnPrimary = coverContrastRatio(Color.White, primary)
    val darkInk = hslToColor(h, min(s, 0.4f), 0.14f)
    val inkOnPrimary = coverContrastRatio(darkInk, primary)
    val onPrimaryBase = if (whiteOnPrimary >= inkOnPrimary) Color.White else darkInk
    val onPrimary = ensureContrast(onPrimaryBase, primary)

    val onContainerCandidate = hslToColor(h, (s * 0.6f).coerceIn(0.2f, 0.5f), if (isDark) 0.92f else 0.20f)
    val onPrimaryContainer = ensureContrast(onContainerCandidate, primaryContainer)

    return base.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        surfaceTint = primary,
    )
}
