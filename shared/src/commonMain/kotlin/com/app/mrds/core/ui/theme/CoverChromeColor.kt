package com.app.mrds.core.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.app.mrds.core.media.ArticleImageLoader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Session cache keyed by cover URL; stores packed ARGB seed (0 = computed with no usable seed). */
internal object CoverSeedCache {
    private val cache = mutableStateMapOf<String, Int>()

    fun isComputed(coverUrl: String): Boolean = cache.containsKey(coverUrl)

    fun seedFor(coverUrl: String?): Color? {
        if (coverUrl.isNullOrBlank()) return null
        val argb = cache[coverUrl] ?: return null
        if (argb == 0) return null
        return argbToColor(argb).copy(alpha = 1f)
    }

    fun put(coverUrl: String, seed: Color?) {
        // Convert RGB channels explicitly rather than reading packed Color.value (color-space encoded).
        val argb = if (seed == null) {
            0
        } else {
            val r = (seed.red.coerceIn(0f, 1f) * 255f).toInt().coerceIn(0, 255) shl 16
            val g = (seed.green.coerceIn(0f, 1f) * 255f).toInt().coerceIn(0, 255) shl 8
            val b = (seed.blue.coerceIn(0f, 1f) * 255f).toInt().coerceIn(0, 255)
            0xFF000000.toInt() or r or g or b
        }
        cache[coverUrl] = argb
    }

    internal fun clearForTest() = cache.clear()
}

/**
 * Resolves the detail chrome color scheme from real cover pixels and crossfades accent roles once loaded.
 * Consumers wrap only reader chrome (read bar, floating toolbar) in MaterialTheme(colorScheme = ...).
 */
@Composable
internal fun rememberCoverChromeScheme(
    loader: ArticleImageLoader,
    coverUrl: String?,
    enabled: Boolean,
    isDark: Boolean,
): ColorScheme {
    val base = MaterialTheme.colorScheme
    if (!enabled || coverUrl.isNullOrBlank()) return base

    var seed by remember(coverUrl, enabled) { mutableStateOf(CoverSeedCache.seedFor(coverUrl)) }

    LaunchedEffect(loader, coverUrl, enabled) {
        if (!enabled || coverUrl.isNullOrBlank() || seed != null || CoverSeedCache.isComputed(coverUrl)) {
            return@LaunchedEffect
        }
        val extracted: Color? = try {
            withContext(Dispatchers.Default) {
                val result = loader.load(coverUrl, previewSize = 64)
                val pixels = sampleImageArgbPixels(result.image, 64)
                extractCoverSeedColor(pixels)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Offline/unreachable/failed cover decode keeps the base accent without surfacing an error popup.
            null
        }
        CoverSeedCache.put(coverUrl, extracted)
        seed = extracted
    }

    val target = remember(base, seed, isDark) { schemeWithCoverSeed(base, seed, isDark) }
    val motionSpec: AnimationSpec<Color> = MaterialTheme.motionScheme.slowEffectsSpec()
    val primary by animateColorAsState(target.primary, animationSpec = motionSpec, label = "coverPrimary")
    val onPrimary by animateColorAsState(target.onPrimary, animationSpec = motionSpec, label = "coverOnPrimary")
    val primaryContainer by animateColorAsState(
        target.primaryContainer,
        animationSpec = motionSpec,
        label = "coverPrimaryContainer",
    )
    val onPrimaryContainer by animateColorAsState(
        target.onPrimaryContainer,
        animationSpec = motionSpec,
        label = "coverOnPrimaryContainer",
    )

    return base.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        surfaceTint = primary,
    )
}
