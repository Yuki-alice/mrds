package com.app.mrds.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.app.mrds.core.model.PaletteStyle
import com.app.mrds.core.model.ThemeAccent
import com.materialkolor.blend.Blend
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.dynamiccolor.DynamicScheme
import com.materialkolor.hct.Hct
import com.materialkolor.palettes.TonalPalette
import com.materialkolor.scheme.SchemeExpressive
import com.materialkolor.scheme.SchemeNeutral
import com.materialkolor.scheme.SchemeRainbow
import com.materialkolor.scheme.SchemeTonalSpot
import com.materialkolor.scheme.SchemeVibrant

/**
 * Runtime HCT scheme generation via MCU (com.materialkolor:material-color-utilities:6.1.0, SPEC_2021,
 * standard contrast 0.0). Every ColorScheme comes from a single DynamicScheme so surface, containers,
 * accent and Fixed roles stay on the same tonal palettes.
 */
private const val SEED_CHROMA = 40.0
private const val SEED_TONE = 40.0
private const val VIBRANT_CONTAINER_CHROMA_CAP = 34.0
private const val VIBRANT_CONTAINER_CHROMA_LIMIT = 36.0

internal val ThemeAccent.hue: Double
    get() = when (this) {
        ThemeAccent.GREEN -> 168.0
        ThemeAccent.BLUE -> 245.0
        ThemeAccent.CLAY -> 45.0
        ThemeAccent.ROSE -> 8.0
        ThemeAccent.AMBER -> 82.0
        ThemeAccent.VIOLET -> 295.0
    }

/** Normalized seed color (HCT chroma 40, tone 40) for swatch dots and previews. */
internal val ThemeAccent.seedColor: Color
    get() = Color(Hct.from(hue, SEED_CHROMA, SEED_TONE).toInt())

private fun mcuColor(argb: Int): Color = Color(argb)

private fun dynamicSchemeFor(accent: ThemeAccent, style: PaletteStyle, dark: Boolean): DynamicScheme {
    val seed = Hct.from(accent.hue, SEED_CHROMA, SEED_TONE)
    val spec = ColorSpec.SpecVersion.SPEC_2021
    val platform = DynamicScheme.Platform.PHONE
    return when (style) {
        PaletteStyle.TONAL_SPOT -> SchemeTonalSpot(seed, dark, 0.0, spec, platform)
        PaletteStyle.VIBRANT -> SchemeVibrant(seed, dark, 0.0, spec, platform)
        PaletteStyle.RAINBOW -> SchemeRainbow(seed, dark, 0.0, spec, platform)
        PaletteStyle.NEUTRAL -> SchemeNeutral(seed, dark, 0.0, spec, platform)
        PaletteStyle.EXPRESSIVE -> SchemeExpressive(seed, dark, 0.0, spec, platform)
    }
}

/**
 * Builds a complete 48-role ColorScheme from MCU. Default surface is the scheme's own Natural surface
 * (Neutral tone 98 soft white, matching all containers on the same Neutral board).
 * Default canvas and containers both come directly from the scheme's own Neutral board so their hue and
 * temperature always match. AMOLED sets black canvas, surfaceDim and surfaceContainerLowest.
 */
internal fun brandBaseColorScheme(
    accent: ThemeAccent,
    style: PaletteStyle,
    dark: Boolean,
    amoledBlack: Boolean = false,
): ColorScheme {
    val s = dynamicSchemeFor(accent, style, dark)
    var primaryContainerValue = s.primaryContainer
    var primaryFixedValue = s.primaryFixed
    var primaryFixedDimValue = s.primaryFixedDim

    // Vibrant in light can push tone-90 container chroma to neon on green seeds; cap container chroma gently.
    if (!dark && style == PaletteStyle.VIBRANT) {
        val pch = Hct.fromInt(primaryContainerValue)
        if (pch.chroma > VIBRANT_CONTAINER_CHROMA_LIMIT) {
            val guardPal = TonalPalette.fromHueAndChroma(pch.hue, VIBRANT_CONTAINER_CHROMA_CAP)
            primaryContainerValue = guardPal.tone(90)
            primaryFixedValue = guardPal.tone(90)
            primaryFixedDimValue = guardPal.tone(80)
        }
    }

    var scheme = lightColorScheme(
        primary = mcuColor(s.primary),
        onPrimary = mcuColor(s.onPrimary),
        primaryContainer = mcuColor(primaryContainerValue),
        onPrimaryContainer = mcuColor(s.onPrimaryContainer),
        inversePrimary = mcuColor(s.inversePrimary),
        secondary = mcuColor(s.secondary),
        onSecondary = mcuColor(s.onSecondary),
        secondaryContainer = mcuColor(s.secondaryContainer),
        onSecondaryContainer = mcuColor(s.onSecondaryContainer),
        tertiary = mcuColor(s.tertiary),
        onTertiary = mcuColor(s.onTertiary),
        tertiaryContainer = mcuColor(s.tertiaryContainer),
        onTertiaryContainer = mcuColor(s.onTertiaryContainer),
        background = mcuColor(s.background),
        onBackground = mcuColor(s.onBackground),
        surface = mcuColor(s.surface),
        onSurface = mcuColor(s.onSurface),
        surfaceVariant = mcuColor(s.surfaceVariant),
        onSurfaceVariant = mcuColor(s.onSurfaceVariant),
        surfaceTint = mcuColor(s.surfaceTint),
        inverseSurface = mcuColor(s.inverseSurface),
        inverseOnSurface = mcuColor(s.inverseOnSurface),
        error = mcuColor(s.error),
        onError = mcuColor(s.onError),
        errorContainer = mcuColor(s.errorContainer),
        onErrorContainer = mcuColor(s.onErrorContainer),
        outline = mcuColor(s.outline),
        outlineVariant = mcuColor(s.outlineVariant),
        scrim = mcuColor(s.scrim),
        surfaceBright = mcuColor(s.surfaceBright),
        surfaceDim = mcuColor(s.surfaceDim),
        surfaceContainerLowest = mcuColor(s.surfaceContainerLowest),
        surfaceContainerLow = mcuColor(s.surfaceContainerLow),
        surfaceContainer = mcuColor(s.surfaceContainer),
        surfaceContainerHigh = mcuColor(s.surfaceContainerHigh),
        surfaceContainerHighest = mcuColor(s.surfaceContainerHighest),
        primaryFixed = mcuColor(primaryFixedValue),
        primaryFixedDim = mcuColor(primaryFixedDimValue),
        onPrimaryFixed = mcuColor(s.onPrimaryFixed),
        onPrimaryFixedVariant = mcuColor(s.onPrimaryFixedVariant),
        secondaryFixed = mcuColor(s.secondaryFixed),
        secondaryFixedDim = mcuColor(s.secondaryFixedDim),
        onSecondaryFixed = mcuColor(s.onSecondaryFixed),
        onSecondaryFixedVariant = mcuColor(s.onSecondaryFixedVariant),
        tertiaryFixed = mcuColor(s.tertiaryFixed),
        tertiaryFixedDim = mcuColor(s.tertiaryFixedDim),
        onTertiaryFixed = mcuColor(s.onTertiaryFixed),
        onTertiaryFixedVariant = mcuColor(s.onTertiaryFixedVariant),
    )

    if (dark && amoledBlack) {
        scheme = scheme.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceDim = Color.Black,
            surfaceContainerLowest = Color.Black,
        )
    }
    return scheme
}

@Immutable
internal data class CustomColorGroup(
    val color: Color,
    val onColor: Color,
    val container: Color,
    val onContainer: Color,
)

@Immutable
internal data class AppSemanticColors(
    val success: CustomColorGroup,
    val warning: CustomColorGroup,
    val hot: CustomColorGroup,
)

private fun customColorGroup(seed: Int, themePrimary: Int, dark: Boolean): CustomColorGroup {
    val harmonized = Blend.harmonize(seed, themePrimary)
    val hct = Hct.fromInt(harmonized)
    val chroma = hct.chroma.coerceIn(20.0, 52.0)
    val pal = TonalPalette.fromHueAndChroma(hct.hue, chroma)
    return CustomColorGroup(
        color = mcuColor(pal.tone(if (dark) 80 else 40)),
        onColor = mcuColor(pal.tone(if (dark) 20 else 100)),
        container = mcuColor(pal.tone(if (dark) 30 else 90)),
        onContainer = mcuColor(pal.tone(if (dark) 90 else 10)),
    )
}

/** Pure deterministic Custom Color groups harmonized to the theme's primary role. */
internal fun appSemanticColors(accent: ThemeAccent, style: PaletteStyle, dark: Boolean): AppSemanticColors {
    val primary = brandBaseColorScheme(accent, style, dark).primary
    val primaryArgb = primary.toArgb()
    return AppSemanticColors(
        success = customColorGroup(0x2E7D5B, primaryArgb, dark),
        warning = customColorGroup(0xA86B00, primaryArgb, dark),
        hot = customColorGroup(0xC8432A, primaryArgb, dark),
    )
}
