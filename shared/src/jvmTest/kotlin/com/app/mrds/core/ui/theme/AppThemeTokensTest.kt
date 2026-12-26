package com.app.mrds.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.app.mrds.core.model.AppPreferences
import com.app.mrds.core.model.PaletteStyle
import com.app.mrds.core.model.ThemeAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AppThemeTokensTest {
    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun allAccentPaletteSchemesHaveContrastSafePairsAndMonotonicSurfaces() = runBlocking {
        data class SurfaceMode(val dark: Boolean, val amoled: Boolean, val label: String)
        data class RenderedScheme(val accent: ThemeAccent, val style: PaletteStyle, val mode: SurfaceMode, val scheme: ColorScheme)

        val surfaceModes = listOf(
            SurfaceMode(dark = false, amoled = false, label = "naturalLight"),
            SurfaceMode(dark = true, amoled = false, label = "standardDark"),
            SurfaceMode(dark = true, amoled = true, label = "amoledDark"),
        )
        val rendered = mutableListOf<RenderedScheme>()
        withContext(Dispatchers.Main) {
            val scene = ImageComposeScene(10, 10, coroutineContext = Dispatchers.Main) {
                for (accent in ThemeAccent.entries) {
                    for (style in PaletteStyle.entries) {
                        for (mode in surfaceModes) {
                            val scheme = appColorScheme(
                                darkTheme = mode.dark,
                                dynamicColor = false,
                                amoledBlack = mode.amoled,
                                accent = accent,
                                paletteStyle = style,
                            )
                            rendered += RenderedScheme(accent, style, mode, scheme)
                        }
                    }
                }
            }
            try {
                scene.render(System.nanoTime()).close()
            } finally {
                scene.close()
            }
        }

        assertEquals(ThemeAccent.entries.size * PaletteStyle.entries.size * surfaceModes.size, rendered.size)
        for (entry in rendered) {
            val s = entry.scheme
            val tag = "${entry.accent}/${entry.style}/${entry.mode.label}"
            for (check in textPairChecks(s)) {
                val ratio = contrast(check.fg, check.bg)
                assertTrue(
                    ratio >= 4.5f,
                    "Contrast $ratio below 4.5 on ${check.name} for $tag",
                )
            }
            assertTrue(
                contrast(s.outline, s.surface) >= 3.0f,
                "outline/surface contrast below 3.0 for $tag",
            )
            val low = s.surfaceContainerLow.luminance()
            val cont = s.surfaceContainer.luminance()
            val high = s.surfaceContainerHigh.luminance()
            val highest = s.surfaceContainerHighest.luminance()
            val monotonicContainers = if (entry.mode.dark) {
                low < cont && cont < high && high < highest
            } else {
                low > cont && cont > high && high > highest
            }
            assertTrue(monotonicContainers, "Container ladder not monotonic for $tag")

            if (entry.mode.dark && entry.mode.amoled) {
                assertEquals(Color.Black, s.background)
                assertEquals(Color.Black, s.surface)
                assertEquals(Color.Black, s.surfaceDim, "AMOLED surfaceDim must equal pure black for $tag")
                assertEquals(Color.Black, s.surfaceContainerLowest)
            } else {
                assertTrue(
                    s.surfaceDim.luminance() <= s.surface.luminance(),
                    "surfaceDim must not be brighter than surface for $tag",
                )
                assertTrue(
                    highest >= s.surfaceDim.luminance(),
                    "surfaceContainerHighest must not be dimmer than surfaceDim for $tag",
                )
            }
            assertEquals(s.surface, s.background)
        }
    }

    @Test
    fun semanticCustomColorGroupsPassContrastAcrossAllAccentPaletteCombinations() {
        for (accent in ThemeAccent.entries) {
            for (style in PaletteStyle.entries) {
                for (dark in listOf(false, true)) {
                    val sem = appSemanticColors(accent, style, dark)
                    val tag = "$accent/$style/dark=$dark"
                    for ((name, group) in listOf("success" to sem.success, "warning" to sem.warning, "hot" to sem.hot)) {
                        assertTrue(contrast(group.onColor, group.color) >= 4.5f, "$name onColor/color failed for $tag")
                        assertTrue(
                            contrast(group.onContainer, group.container) >= 4.5f,
                            "$name onContainer/container failed for $tag",
                        )
                    }
                }
            }
        }
    }

    @Test
    fun readingBodyLeadingStaysInComfortableEditorialRangeAndDefaultLineWidthIs640() {
        val compact = AppTypography.bodyLarge.readerBody(16, compact = true)
        val wide = AppTypography.bodyLarge.readerBody(16, compact = false)
        assertEquals(1.76f, compact.lineHeight.value / compact.fontSize.value, absoluteTolerance = 0.01f)
        assertEquals(1.74f, wide.lineHeight.value / wide.fontSize.value, absoluteTolerance = 0.01f)
        assertEquals(640, AppPreferences().maxLineWidthDp)
        assertEquals(PaletteStyle.TONAL_SPOT, AppPreferences().paletteStyle)
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun naturalCanvasMatchesDynamicSchemeSurfaceAndAmoledStaysBlack() = runBlocking {
        val schemes = mutableListOf<ColorScheme>()
        withContext(Dispatchers.Main) {
            val scene = ImageComposeScene(10, 10, coroutineContext = Dispatchers.Main) {
                schemes += appColorScheme(false, dynamicColor = false, amoledBlack = false, accent = ThemeAccent.VIOLET, paletteStyle = PaletteStyle.VIBRANT)
                schemes += appColorScheme(true, dynamicColor = false, amoledBlack = true, accent = ThemeAccent.VIOLET, paletteStyle = PaletteStyle.VIBRANT)
            }
            try {
                scene.render(System.nanoTime()).close()
            } finally {
                scene.close()
            }
        }
        assertEquals(2, schemes.size)
        val natural = schemes[0]
        val amoled = schemes[1]
        val expectedNatural = brandBaseColorScheme(ThemeAccent.VIOLET, PaletteStyle.VIBRANT, dark = false)
        assertEquals(expectedNatural.surface, natural.background)
        assertEquals(natural.surface, natural.background)
        assertTrue(natural.surface.luminance() > 0.9f)
        assertTrue(natural.surfaceContainerLowest.luminance() >= natural.surface.luminance())
        assertEquals(Color.Black, amoled.background)
        assertEquals(Color.Black, amoled.surface)
        assertEquals(Color.Black, amoled.surfaceDim)
        assertTrue(contrast(natural.onSurfaceVariant, natural.surfaceContainerLow) >= 4.5f)
    }

    private data class PairCheck(val name: String, val fg: Color, val bg: Color)

    private fun textPairChecks(s: ColorScheme) = listOf(
        PairCheck("primary/onPrimary", s.onPrimary, s.primary),
        PairCheck("primary/background", s.primary, s.background),
        PairCheck("primary/surface", s.primary, s.surface),
        PairCheck("primary/surfaceContainerLow", s.primary, s.surfaceContainerLow),
        PairCheck("primaryContainer", s.onPrimaryContainer, s.primaryContainer),
        PairCheck("secondary", s.secondary, s.background),
        PairCheck("onSecondary", s.onSecondary, s.secondary),
        PairCheck("secondaryContainer", s.onSecondaryContainer, s.secondaryContainer),
        PairCheck("tertiary", s.tertiary, s.background),
        PairCheck("onTertiary", s.onTertiary, s.tertiary),
        PairCheck("tertiaryContainer", s.onTertiaryContainer, s.tertiaryContainer),
        PairCheck("primaryFixed", s.onPrimaryFixed, s.primaryFixed),
        PairCheck("primaryFixedVariant", s.onPrimaryFixedVariant, s.primaryFixed),
        PairCheck("secondaryFixed", s.onSecondaryFixed, s.secondaryFixed),
        PairCheck("secondaryFixedVariant", s.onSecondaryFixedVariant, s.secondaryFixed),
        PairCheck("tertiaryFixed", s.onTertiaryFixed, s.tertiaryFixed),
        PairCheck("tertiaryFixedVariant", s.onTertiaryFixedVariant, s.tertiaryFixed),
        PairCheck("inversePair", s.inverseOnSurface, s.inverseSurface),
        PairCheck("onSurface/surface", s.onSurface, s.surface),
        PairCheck("onSurfaceVariant/surface", s.onSurfaceVariant, s.surface),
        PairCheck("onSurfaceVariant/lowest", s.onSurfaceVariant, s.surfaceContainerLowest),
        PairCheck("onSurfaceVariant/low", s.onSurfaceVariant, s.surfaceContainerLow),
        PairCheck("onSurfaceVariant/container", s.onSurfaceVariant, s.surfaceContainer),
        PairCheck("onSurfaceVariant/high", s.onSurfaceVariant, s.surfaceContainerHigh),
        PairCheck("onSurfaceVariant/highest", s.onSurfaceVariant, s.surfaceContainerHighest),
        PairCheck("errorPair", s.onError, s.error),
        PairCheck("errorContainerPair", s.onErrorContainer, s.errorContainer),
        PairCheck("onSurface/low", s.onSurface, s.surfaceContainerLow),
        PairCheck("onSurface/container", s.onSurface, s.surfaceContainer),
        PairCheck("onSurface/high", s.onSurface, s.surfaceContainerHigh),
        PairCheck("onSurface/highest", s.onSurface, s.surfaceContainerHighest),
    )

    private fun contrast(foreground: Color, background: Color): Float {
        val l1 = foreground.luminance()
        val l2 = background.luminance()
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return (lighter + 0.05f) / (darker + 0.05f)
    }
}
