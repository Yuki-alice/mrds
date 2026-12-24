package com.app.mrds.core.ui.theme

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.app.mrds.core.model.AppPreferences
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
    fun allAccentSchemesHaveContrastSafePairsAndNeutralOrAmoledSurfaces() = runBlocking {
        data class RenderedScheme(val label: String, val dark: Boolean, val amoled: Boolean, val scheme: ColorScheme)
        val rendered = mutableListOf<RenderedScheme>()
        withContext(Dispatchers.Main) {
            val scene = ImageComposeScene(10, 10, coroutineContext = Dispatchers.Main) {
                for (accent in ThemeAccent.entries) {
                    for (dark in listOf(false, true)) {
                        for (amoled in listOf(false, true)) {
                            val scheme = appColorScheme(dark, dynamicColor = false, amoledBlack = amoled, accent = accent)
                            rendered += RenderedScheme("$accent", dark, amoled, scheme)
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
        assertEquals(ThemeAccent.entries.size * 4, rendered.size)
        for (entry in rendered) {
            for (check in colorPairChecks(entry.scheme)) {
                val ratio = contrast(check.fg, check.bg)
                assertTrue(
                    ratio >= 4.5f,
                    "Contrast $ratio below 4.5 on ${check.name} for ${entry.label} dark=${entry.dark} amoled=${entry.amoled}",
                )
            }
            if (entry.dark && entry.amoled) assertEquals(Color.Black, entry.scheme.background)
        }
        for (accent in ThemeAccent.entries) {
            val light = rendered.first { it.label == accent.name && !it.dark && !it.amoled }.scheme
            assertEquals(0.999f, light.surfaceContainerLowest.luminance(), absoluteTolerance = 0.001f)
            assertTrue(light.surfaceContainerLow.luminance() < light.surfaceContainerLowest.luminance())
        }
    }

    @Test
    fun readingBodyLeadingStaysInComfortableEditorialRangeAndDefaultLineWidthIs640() {
        val compact = AppTypography.bodyLarge.readerBody(16, compact = true)
        val wide = AppTypography.bodyLarge.readerBody(16, compact = false)
        assertEquals(1.76f, compact.lineHeight.value / compact.fontSize.value, absoluteTolerance = 0.01f)
        assertEquals(1.74f, wide.lineHeight.value / wide.fontSize.value, absoluteTolerance = 0.01f)
        assertEquals(640, AppPreferences().maxLineWidthDp)
        assertTrue(AppPreferences().warmPaperSurface)
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun warmPaperSurfaceIsOptionalForLightCanvasAndAmoledStaysBlack() = runBlocking {
        val schemes = mutableListOf<ColorScheme>()
        withContext(Dispatchers.Main) {
            val scene = ImageComposeScene(10, 10, coroutineContext = Dispatchers.Main) {
                schemes += appColorScheme(false, dynamicColor = false, amoledBlack = false, warmPaperSurface = true)
                schemes += appColorScheme(false, dynamicColor = false, amoledBlack = false, warmPaperSurface = false)
                schemes += appColorScheme(true, dynamicColor = false, amoledBlack = true, warmPaperSurface = true)
            }
            try {
                scene.render(System.nanoTime()).close()
            } finally {
                scene.close()
            }
        }
        assertEquals(3, schemes.size)
        val paper = schemes[0]
        val pureWhite = schemes[1]
        val amoled = schemes[2]
        assertEquals(Color(0xFFFAF9F6), paper.background)
        assertEquals(Color(0xFFFFFFFF), pureWhite.background)
        assertEquals(Color.Black, amoled.background)
        assertTrue(contrast(paper.onBackground, paper.background) >= 4.5f)
        assertTrue(contrast(paper.onSurfaceVariant, paper.surfaceContainerLow) >= 4.5f)
    }

    private data class PairCheck(val name: String, val fg: Color, val bg: Color)

    private fun colorPairChecks(s: ColorScheme) = listOf(
        PairCheck("primary/onPrimary", s.onPrimary, s.primary),
        PairCheck("primary/background", s.primary, s.background),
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
    )

    private fun contrast(foreground: Color, background: Color): Float {
        val l1 = foreground.luminance()
        val l2 = background.luminance()
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return (lighter + 0.05f) / (darker + 0.05f)
    }
}
