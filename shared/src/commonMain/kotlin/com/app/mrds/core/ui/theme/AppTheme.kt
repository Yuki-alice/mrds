package com.app.mrds.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.expressiveLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.app.mrds.core.model.ThemeAccent
import com.app.mrds.core.model.ThemeMode
import com.app.mrds.core.ui.icon.ProvideAppIcons
import kotlin.math.absoluteValue

@Immutable
internal data class SemanticColors(
    val hotBadgeContainer: Color,
    val hotBadgeContent: Color,
    val offlineSuccessContainer: Color,
    val offlineSuccessContent: Color,
    val warningContainer: Color,
    val warningContent: Color,
    val mediaScrim: Color,
    val hairlineDivider: Color,
)

private val LightSemanticColors = SemanticColors(
    hotBadgeContainer = Color(0xFFFFE9E2),
    hotBadgeContent = Color(0xFFB03C1C),
    offlineSuccessContainer = Color(0xFFE2F4EC),
    offlineSuccessContent = Color(0xFF0E6B4E),
    warningContainer = Color(0xFFFFF2D6),
    warningContent = Color(0xFF7C5600),
    mediaScrim = Color(0x99000000),
    hairlineDivider = Color(0x14202C28),
)

private val DarkSemanticColors = SemanticColors(
    hotBadgeContainer = Color(0xFF4A2218),
    hotBadgeContent = Color(0xFFFFB59D),
    offlineSuccessContainer = Color(0xFF153B2E),
    offlineSuccessContent = Color(0xFF93E3C1),
    warningContainer = Color(0xFF44330E),
    warningContent = Color(0xFFF7C96E),
    mediaScrim = Color(0xB3000000),
    hairlineDivider = Color(0x1EFFFFFF),
)

internal val LocalSemanticColors = staticCompositionLocalOf { LightSemanticColors }

internal object ThemeExtras {
    // The quiet navigation surface that joins the rail and the spaces between panes.
    val workspace: Color
        @Composable @ReadOnlyComposable
        get() {
            val colors = MaterialTheme.colorScheme
            return if (colors.background == Color.Black) Color.Black else colors.surfaceContainerLow
        }

    val semantic: SemanticColors
        @Composable
        @ReadOnlyComposable
        get() = LocalSemanticColors.current
}

/**
 * MRDS Complete palette — white content surfaces, a pale green-tinted chrome, ink-green accents.
 * The raw anchors come from the approved design: #FFFFFF / #F1F6F4 / #181F1D / #646D69 / #E2E8E5
 * / #006956 / #B8EFDD.
 */
private val InkGreenLight: ColorScheme = lightColorScheme(
    primary = Color(0xFF006956),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFB8EFDD),
    onPrimaryContainer = Color(0xFF054B3D),
    secondary = Color(0xFF4A635C),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCDE9E0),
    onSecondaryContainer = Color(0xFF0B3B31),
    tertiary = Color(0xFF44655B),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFC7E9DE),
    onTertiaryContainer = Color(0xFF0C3D32),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF181F1D),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF181F1D),
    surfaceVariant = Color(0xFFE7EEEA),
    onSurfaceVariant = Color(0xFF646D69),
    surfaceTint = Color(0xFF006956),
    inverseSurface = Color(0xFF2C3330),
    inverseOnSurface = Color(0xFFEFF5F2),
    inversePrimary = Color(0xFF86D9BE),
    outline = Color(0xFF7C8782),
    outlineVariant = Color(0xFFE2E8E5),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFDCE4E1),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF1F6F4),
    surfaceContainer = Color(0xFFEDF3F0),
    surfaceContainerHigh = Color(0xFFE8EFEC),
    surfaceContainerHighest = Color(0xFFE2E8E5),
    primaryFixed = Color(0xFFB8EFDD),
    primaryFixedDim = Color(0xFF86D9BE),
    onPrimaryFixed = Color(0xFF054B3D),
    onPrimaryFixedVariant = Color(0xFF0A5B4A),
    secondaryFixed = Color(0xFFCDE9E0),
    secondaryFixedDim = Color(0xFFA8CCC0),
    onSecondaryFixed = Color(0xFF0B3B31),
    onSecondaryFixedVariant = Color(0xFF314A44),
    tertiaryFixed = Color(0xFFC7E9DE),
    tertiaryFixedDim = Color(0xFFA8CCC0),
    onTertiaryFixed = Color(0xFF0C3D32),
    onTertiaryFixedVariant = Color(0xFF2C4A43),
)

private val InkGreenDark: ColorScheme = darkColorScheme(
    primary = Color(0xFF83DEC1),
    onPrimary = Color(0xFF05392C),
    primaryContainer = Color(0xFF255747),
    onPrimaryContainer = Color(0xFFAFF3D9),
    secondary = Color(0xFFA8CCC0),
    onSecondary = Color(0xFF0B3B31),
    secondaryContainer = Color(0xFF2C4A43),
    onSecondaryContainer = Color(0xFFC6E9DF),
    tertiary = Color(0xFF8ACFC0),
    onTertiary = Color(0xFF053930),
    tertiaryContainer = Color(0xFF255048),
    onTertiaryContainer = Color(0xFFBEEFE4),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF121615),
    onBackground = Color(0xFFF0F5F2),
    surface = Color(0xFF121615),
    onSurface = Color(0xFFF0F5F2),
    surfaceVariant = Color(0xFF232C29),
    onSurfaceVariant = Color(0xFFB9C4BF),
    surfaceTint = Color(0xFF83DEC1),
    inverseSurface = Color(0xFFE0E8E4),
    inverseOnSurface = Color(0xFF2A3330),
    inversePrimary = Color(0xFF006956),
    outline = Color(0xFF7C8883),
    outlineVariant = Color(0xFF2E3633),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF35403C),
    surfaceDim = Color(0xFF121615),
    surfaceContainerLowest = Color(0xFF0C100F),
    surfaceContainerLow = Color(0xFF171E1C),
    surfaceContainer = Color(0xFF1A211F),
    surfaceContainerHigh = Color(0xFF1E2623),
    surfaceContainerHighest = Color(0xFF2A322F),
    primaryFixed = Color(0xFFB8EFDD),
    primaryFixedDim = Color(0xFF83DEC1),
    onPrimaryFixed = Color(0xFF054B3D),
    onPrimaryFixedVariant = Color(0xFF0A5B4A),
    secondaryFixed = Color(0xFFCDE9E0),
    secondaryFixedDim = Color(0xFFA8CCC0),
    onSecondaryFixed = Color(0xFF0B3B31),
    onSecondaryFixedVariant = Color(0xFF314A44),
    tertiaryFixed = Color(0xFFC7E9DE),
    tertiaryFixedDim = Color(0xFFA8CCC0),
    onTertiaryFixed = Color(0xFF0C3D32),
    onTertiaryFixedVariant = Color(0xFF2C4A43),
)

/** The three approved theme colours: 松绿 (default), 海蓝, 陶土. */
internal fun ColorScheme.withThemeAccent(accent: ThemeAccent, dark: Boolean): ColorScheme =
    when (accent) {
        ThemeAccent.GREEN -> this
        ThemeAccent.BLUE -> if (!dark) copy(
            primary = Color(0xFF2C5D98),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFCEE3FF),
            onPrimaryContainer = Color(0xFF0B437B),
            secondaryContainer = Color(0xFFD8E5F8),
            onSecondaryContainer = Color(0xFF102E4E),
            surfaceTint = Color(0xFF2C5D98),
            surfaceContainerLow = Color(0xFFF1F5FB),
            surfaceContainer = Color(0xFFEAF1FA),
            surfaceContainerHigh = Color(0xFFE7EEF6),
            surfaceContainerHighest = Color(0xFFDCE6F1),
        ) else copy(
            primary = Color(0xFFABCAFA),
            onPrimary = Color(0xFF0B2D4E),
            primaryContainer = Color(0xFF304D70),
            onPrimaryContainer = Color(0xFFE2EEFF),
            secondaryContainer = Color(0xFF20344A),
            onSecondaryContainer = Color(0xFFD6E6FF),
            surfaceTint = Color(0xFFABCAFA),
            surfaceContainerLow = Color(0xFF171E26),
            surfaceContainer = Color(0xFF1A2129),
            surfaceContainerHigh = Color(0xFF1E2630),
            surfaceContainerHighest = Color(0xFF2A333F),
        )
        ThemeAccent.CLAY -> if (!dark) copy(
            primary = Color(0xFF945034),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFFFDBCA),
            onPrimaryContainer = Color(0xFF703B24),
            secondaryContainer = Color(0xFFF6E0D3),
            onSecondaryContainer = Color(0xFF4A2B1C),
            surfaceTint = Color(0xFF945034),
            surfaceContainerLow = Color(0xFFFAF3EE),
            surfaceContainer = Color(0xFFFCF4EE),
            surfaceContainerHigh = Color(0xFFF6EBE4),
            surfaceContainerHighest = Color(0xFFF0E1D8),
        ) else copy(
            primary = Color(0xFFFFBC99),
            onPrimary = Color(0xFF552B16),
            primaryContainer = Color(0xFF653821),
            onPrimaryContainer = Color(0xFFFFE2CE),
            secondaryContainer = Color(0xFF412A1F),
            onSecondaryContainer = Color(0xFFFFDBC8),
            surfaceTint = Color(0xFFFFBC99),
            surfaceContainerLow = Color(0xFF1E1917),
            surfaceContainer = Color(0xFF221B18),
            surfaceContainerHigh = Color(0xFF2A211D),
            surfaceContainerHighest = Color(0xFF382C26),
        )
    }

private val CoverPaletteAccents = listOf(
    Color(0xFF2E639E),
    Color(0xFF3A6B5C),
    Color(0xFF7B4E6E),
    Color(0xFF8C5A32),
    Color(0xFF3D5E80),
    Color(0xFF615487),
)

private val CoverPaletteAccentsDark = listOf(
    Color(0xFF9AC5FF),
    Color(0xFF8AD4BC),
    Color(0xFFE5B3D7),
    Color(0xFFF3BA8C),
    Color(0xFFA6C8EA),
    Color(0xFFCBBDF4),
)

/**
 * Design-neutral content surfaces used when a dynamic (wallpaper-derived) scheme is active:
 * the accent may change, but the reading surface stays white / ink text like the approved design.
 */
internal fun ColorScheme.withNeutralReadingSurfaces(
    isDark: Boolean,
    amoledBlack: Boolean,
): ColorScheme {
    if (!isDark) {
        return copy(
            background = Color(0xFFFFFFFF),
            onBackground = Color(0xFF181F1D),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF181F1D),
            surfaceVariant = Color(0xFFE7EEEA),
            onSurfaceVariant = Color(0xFF646D69),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFF1F6F4),
            surfaceContainer = Color(0xFFEDF3F0),
            surfaceContainerHigh = Color(0xFFE8EFEC),
            surfaceContainerHighest = Color(0xFFE2E8E5),
            outline = Color(0xFF7C8782),
            outlineVariant = Color(0xFFE2E8E5),
        )
    }
    if (amoledBlack) {
        return copy(
            background = Color(0xFF000000),
            onBackground = Color(0xFFF0F5F2),
            surface = Color(0xFF000000),
            onSurface = Color(0xFFF0F5F2),
            surfaceVariant = Color(0xFF1B2220),
            onSurfaceVariant = Color(0xFFB9C4BF),
            surfaceContainerLowest = Color(0xFF000000),
            surfaceContainerLow = Color(0xFF0C100F),
            surfaceContainer = Color(0xFF101514),
            surfaceContainerHigh = Color(0xFF161C1A),
            surfaceContainerHighest = Color(0xFF1F2624),
            outline = Color(0xFF7C8883),
            outlineVariant = Color(0xFF2E3633),
        )
    }
    return copy(
        background = Color(0xFF121615),
        onBackground = Color(0xFFF0F5F2),
        surface = Color(0xFF121615),
        onSurface = Color(0xFFF0F5F2),
        surfaceVariant = Color(0xFF232C29),
        onSurfaceVariant = Color(0xFFB9C4BF),
        surfaceContainerLowest = Color(0xFF0C100F),
        surfaceContainerLow = Color(0xFF171E1C),
        surfaceContainer = Color(0xFF1A211F),
        surfaceContainerHigh = Color(0xFF1E2623),
        surfaceContainerHighest = Color(0xFF2A322F),
        outline = Color(0xFF7C8883),
        outlineVariant = Color(0xFF2E3633),
    )
}

/**
 * Applies a subtle deterministic cover-derived accent tint on chrome tokens for detail reading,
 * while preserving neutral content surfaces.
 */
internal fun tintColorSchemeForCover(
    base: ColorScheme,
    seedKey: String,
    isDark: Boolean,
    enabled: Boolean,
): ColorScheme {
    if (!enabled || seedKey.isBlank()) return base
    val hash = seedKey.hashCode().absoluteValue
    val accent = if (isDark) {
        CoverPaletteAccentsDark[hash % CoverPaletteAccentsDark.size]
    } else {
        CoverPaletteAccents[hash % CoverPaletteAccents.size]
    }
    val containerTint = if (isDark) {
        lerp(base.primaryContainer, accent, 0.28f)
    } else {
        lerp(base.primaryContainer, accent, 0.20f)
    }
    return base.copy(
        primary = lerp(base.primary, accent, 0.42f),
        primaryContainer = containerTint,
        secondaryContainer = lerp(base.secondaryContainer, accent, 0.24f),
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AppTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    amoledBlack: Boolean = false,
    dynamicColor: Boolean = true,
    accent: ThemeAccent = ThemeAccent.GREEN,
    colorSchemeOverride: ColorScheme? = null,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val resolvedScheme = appColorScheme(darkTheme, dynamicColor, amoledBlack, colorSchemeOverride, accent)
    val semantic = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalSemanticColors provides semantic) {
        MaterialExpressiveTheme(
            colorScheme = resolvedScheme,
            motionScheme = MotionScheme.expressive(),
            typography = AppTypography,
            content = { ProvideAppIcons(content) },
        )
    }
}

@Composable
internal fun appColorScheme(
    darkTheme: Boolean,
    dynamicColor: Boolean,
    amoledBlack: Boolean,
    colorSchemeOverride: ColorScheme? = null,
    accent: ThemeAccent = ThemeAccent.GREEN,
): ColorScheme {
    val dynamicScheme = if (dynamicColor && colorSchemeOverride == null) platformDynamicColorScheme(darkTheme) else null
    if (colorSchemeOverride != null) return colorSchemeOverride.withNeutralReadingSurfaces(darkTheme, amoledBlack)
    if (dynamicScheme != null) return dynamicScheme.withNeutralReadingSurfaces(darkTheme, amoledBlack)
    val base = (if (darkTheme) InkGreenDark else InkGreenLight).withThemeAccent(accent, darkTheme)
    return base.withNeutralReadingSurfaces(darkTheme, amoledBlack)
}

/** Kept for callers that only need the accent-name label; theme accents are persisted as ThemeAccent. */
internal val ThemeAccent.displayName: String
    get() = when (this) {
        ThemeAccent.GREEN -> "松绿"
        ThemeAccent.BLUE -> "海蓝"
        ThemeAccent.CLAY -> "陶土"
    }

// Unused alias kept so old imports of the previous expressive seed keep compiling during the refactor.
@Suppress("unused")
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun expressiveSeedFallback(): ColorScheme = expressiveLightColorScheme()
