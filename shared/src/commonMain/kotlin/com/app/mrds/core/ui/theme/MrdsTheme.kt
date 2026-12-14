package com.app.mrds.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.expressiveLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.app.mrds.core.model.ThemeMode
import kotlin.math.absoluteValue

@Immutable
internal data class MrdsSemanticColors(
    val hotBadgeContainer: Color,
    val hotBadgeContent: Color,
    val offlineSuccessContainer: Color,
    val offlineSuccessContent: Color,
    val warningContainer: Color,
    val warningContent: Color,
    val mediaScrim: Color,
    val hairlineDivider: Color,
)

private val LightSemanticColors = MrdsSemanticColors(
    hotBadgeContainer = Color(0xFFFFEAE4),
    hotBadgeContent = Color(0xFFB33818),
    offlineSuccessContainer = Color(0xFFE3F3EA),
    offlineSuccessContent = Color(0xFF146C43),
    warningContainer = Color(0xFFFFF3DC),
    warningContent = Color(0xFF8C5300),
    mediaScrim = Color(0x99000000),
    hairlineDivider = Color(0x14000000),
)

private val DarkSemanticColors = MrdsSemanticColors(
    hotBadgeContainer = Color(0xFF4B2118),
    hotBadgeContent = Color(0xFFFFB5A0),
    offlineSuccessContainer = Color(0xFF163826),
    offlineSuccessContent = Color(0xFF8BE2B0),
    warningContainer = Color(0xFF44300E),
    warningContent = Color(0xFFF6C873),
    mediaScrim = Color(0xB3000000),
    hairlineDivider = Color(0x1EFFFFFF),
)

internal val LocalMrdsSemanticColors = staticCompositionLocalOf { LightSemanticColors }

internal object MrdsThemeExtras {
    val semantic: MrdsSemanticColors
        @Composable
        @ReadOnlyComposable
        get() = LocalMrdsSemanticColors.current
}

// Neutral content surfaces while keeping MD3 Expressive brand / dynamic accents on chrome.
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val ExpressiveSeedLight: ColorScheme = expressiveLightColorScheme().copy(
    primary = Color(0xFF285EA7),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD6E3FF),
    onPrimaryContainer = Color(0xFF001B3E),
    secondary = Color(0xFF4F5F78),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD7E3F8),
    onSecondaryContainer = Color(0xFF101C2F),
    tertiary = Color(0xFF6B5778),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF3DAFF),
    onTertiaryContainer = Color(0xFF251432),
)

private val ExpressiveSeedDark: ColorScheme = darkColorScheme().copy(
    primary = Color(0xFFA9C7FF),
    onPrimary = Color(0xFF003063),
    primaryContainer = Color(0xFF0B458B),
    onPrimaryContainer = Color(0xFFD6E3FF),
    secondary = Color(0xFFBBC7DF),
    onSecondary = Color(0xFF253145),
    secondaryContainer = Color(0xFF3C475C),
    onSecondaryContainer = Color(0xFFD7E3F8),
    tertiary = Color(0xFFD7BEE4),
    onTertiary = Color(0xFF3B2948),
    tertiaryContainer = Color(0xFF52405F),
    onTertiaryContainer = Color(0xFFF3DAFF),
)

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

internal fun ColorScheme.withNeutralReadingSurfaces(
    isDark: Boolean,
    amoledBlack: Boolean,
): ColorScheme {
    if (!isDark) {
        return copy(
            background = Color(0xFFFAFAFA),
            onBackground = Color(0xFF18181B),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF18181B),
            surfaceVariant = Color(0xFFE8E8ED),
            onSurfaceVariant = Color(0xFF52525B),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFF5F5F7),
            surfaceContainer = Color(0xFFEFEFF2),
            surfaceContainerHigh = Color(0xFFE9E9EE),
            surfaceContainerHighest = Color(0xFFE2E2E8),
            outline = Color(0xFF8E8E98),
            outlineVariant = Color(0xFFDCDCDE),
        )
    }
    if (amoledBlack) {
        return copy(
            background = Color(0xFF000000),
            onBackground = Color(0xFFF4F4F5),
            surface = Color(0xFF000000),
            onSurface = Color(0xFFF4F4F5),
            surfaceVariant = Color(0xFF1B1B1F),
            onSurfaceVariant = Color(0xFFA1A1AA),
            surfaceContainerLowest = Color(0xFF000000),
            surfaceContainerLow = Color(0xFF0A0A0C),
            surfaceContainer = Color(0xFF121215),
            surfaceContainerHigh = Color(0xFF1A1A1E),
            surfaceContainerHighest = Color(0xFF232328),
            outline = Color(0xFF62626B),
            outlineVariant = Color(0xFF27272C),
        )
    }
    return copy(
        background = Color(0xFF121214),
        onBackground = Color(0xFFF4F4F5),
        surface = Color(0xFF161618),
        onSurface = Color(0xFFF4F4F5),
        surfaceVariant = Color(0xFF27272C),
        onSurfaceVariant = Color(0xFFA1A1AA),
        surfaceContainerLowest = Color(0xFF0E0E10),
        surfaceContainerLow = Color(0xFF1C1C1F),
        surfaceContainer = Color(0xFF222226),
        surfaceContainerHigh = Color(0xFF2A2A2F),
        surfaceContainerHighest = Color(0xFF323238),
        outline = Color(0xFF71717A),
        outlineVariant = Color(0xFF2E2E34),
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
internal fun MrdsTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    amoledBlack: Boolean = false,
    dynamicColor: Boolean = true,
    colorSchemeOverride: ColorScheme? = null,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val dynamicScheme = if (dynamicColor) platformDynamicColorScheme(darkTheme) else null
    val resolvedScheme = (colorSchemeOverride ?: dynamicScheme ?: if (darkTheme) {
        ExpressiveSeedDark
    } else {
        ExpressiveSeedLight
    }).withNeutralReadingSurfaces(
        isDark = darkTheme,
        amoledBlack = amoledBlack,
    )
    val semantic = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalMrdsSemanticColors provides semantic) {
        MaterialExpressiveTheme(
            colorScheme = resolvedScheme,
            motionScheme = MotionScheme.expressive(),
            content = content,
        )
    }
}
