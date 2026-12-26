package com.app.mrds.core.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.app.mrds.core.model.PaletteStyle
import com.app.mrds.core.model.ThemeAccent
import com.app.mrds.core.model.ThemeMode
import com.app.mrds.core.ui.icon.ProvideAppIcons

private const val ThemeTransitionDurationMs = 300

internal val LocalAppSemanticColors = staticCompositionLocalOf {
    appSemanticColors(ThemeAccent.GREEN, PaletteStyle.TONAL_SPOT, dark = false)
}

internal object ThemeExtras {
    /** Quiet navigation surface shared by the rail and the outer adaptive shell (tinted by seed Neutral). */
    val workspace: Color
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.surfaceContainer

    val semantic: AppSemanticColors
        @Composable
        @ReadOnlyComposable
        get() = LocalAppSemanticColors.current
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AppTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    amoledBlack: Boolean = false,
    dynamicColor: Boolean = true,
    accent: ThemeAccent = ThemeAccent.GREEN,
    paletteStyle: PaletteStyle = PaletteStyle.TONAL_SPOT,
    colorSchemeOverride: ColorScheme? = null,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val targetScheme = appColorScheme(
        darkTheme = darkTheme,
        dynamicColor = dynamicColor,
        amoledBlack = amoledBlack,
        colorSchemeOverride = colorSchemeOverride,
        accent = accent,
        paletteStyle = paletteStyle,
    )
    val resolvedScheme = animateColorScheme(targetScheme)
    val semantic = remember(accent, paletteStyle, darkTheme) {
        appSemanticColors(accent, paletteStyle, darkTheme)
    }

    CompositionLocalProvider(LocalAppSemanticColors provides semantic) {
        MaterialExpressiveTheme(
            colorScheme = resolvedScheme,
            motionScheme = MotionScheme.expressive(),
            typography = AppTypography,
            shapes = AppShapes,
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
    paletteStyle: PaletteStyle = PaletteStyle.TONAL_SPOT,
): ColorScheme {
    val staticScheme = if (dynamicColor || colorSchemeOverride != null) {
        null
    } else {
        remember(accent, paletteStyle, darkTheme, amoledBlack) {
            brandBaseColorScheme(
                accent = accent,
                style = paletteStyle,
                dark = darkTheme,
                amoledBlack = amoledBlack,
            )
        }
    }
    if (staticScheme != null) return staticScheme

    val dynamicScheme = if (dynamicColor && colorSchemeOverride == null) platformDynamicColorScheme(darkTheme) else null
    val baseScheme = colorSchemeOverride ?: dynamicScheme ?: brandBaseColorScheme(accent, paletteStyle, darkTheme)
    return baseScheme.withAmoledCanvas(darkTheme, amoledBlack)
}

private fun ColorScheme.withAmoledCanvas(darkTheme: Boolean, amoledBlack: Boolean): ColorScheme =
    if (darkTheme && amoledBlack) {
        copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceDim = Color.Black,
            surfaceContainerLowest = Color.Black,
        )
    } else {
        this
    }

@Composable
private fun animateColorScheme(target: ColorScheme): ColorScheme {
    val spec = remember { tween<Color>(durationMillis = ThemeTransitionDurationMs) }
    @Composable fun a(value: Color, label: String): Color =
        animateColorAsState(targetValue = value, animationSpec = spec, label = label).value

    return target.copy(
        primary = a(target.primary, "p"),
        onPrimary = a(target.onPrimary, "op"),
        primaryContainer = a(target.primaryContainer, "pc"),
        onPrimaryContainer = a(target.onPrimaryContainer, "opc"),
        inversePrimary = a(target.inversePrimary, "ip"),
        secondary = a(target.secondary, "s"),
        onSecondary = a(target.onSecondary, "os"),
        secondaryContainer = a(target.secondaryContainer, "sc"),
        onSecondaryContainer = a(target.onSecondaryContainer, "osc"),
        tertiary = a(target.tertiary, "t"),
        onTertiary = a(target.onTertiary, "ot"),
        tertiaryContainer = a(target.tertiaryContainer, "tc"),
        onTertiaryContainer = a(target.onTertiaryContainer, "otc"),
        background = a(target.background, "bg"),
        onBackground = a(target.onBackground, "obg"),
        surface = a(target.surface, "sf"),
        onSurface = a(target.onSurface, "osf"),
        surfaceVariant = a(target.surfaceVariant, "sv"),
        onSurfaceVariant = a(target.onSurfaceVariant, "osv"),
        surfaceTint = a(target.surfaceTint, "st"),
        inverseSurface = a(target.inverseSurface, "isf"),
        inverseOnSurface = a(target.inverseOnSurface, "iosf"),
        error = a(target.error, "er"),
        onError = a(target.onError, "oer"),
        errorContainer = a(target.errorContainer, "erc"),
        onErrorContainer = a(target.onErrorContainer, "oerc"),
        outline = a(target.outline, "ol"),
        outlineVariant = a(target.outlineVariant, "olv"),
        scrim = a(target.scrim, "scr"),
        surfaceBright = a(target.surfaceBright, "sb"),
        surfaceDim = a(target.surfaceDim, "sd"),
        surfaceContainerLowest = a(target.surfaceContainerLowest, "scl"),
        surfaceContainerLow = a(target.surfaceContainerLow, "sclo"),
        surfaceContainer = a(target.surfaceContainer, "scn"),
        surfaceContainerHigh = a(target.surfaceContainerHigh, "sch"),
        surfaceContainerHighest = a(target.surfaceContainerHighest, "schs"),
        primaryFixed = a(target.primaryFixed, "pf"),
        primaryFixedDim = a(target.primaryFixedDim, "pfd"),
        onPrimaryFixed = a(target.onPrimaryFixed, "opf"),
        onPrimaryFixedVariant = a(target.onPrimaryFixedVariant, "opfv"),
        secondaryFixed = a(target.secondaryFixed, "sf2"),
        secondaryFixedDim = a(target.secondaryFixedDim, "sfd"),
        onSecondaryFixed = a(target.onSecondaryFixed, "osf2"),
        onSecondaryFixedVariant = a(target.onSecondaryFixedVariant, "osfv"),
        tertiaryFixed = a(target.tertiaryFixed, "tf"),
        tertiaryFixedDim = a(target.tertiaryFixedDim, "tfd"),
        onTertiaryFixed = a(target.onTertiaryFixed, "otf"),
        onTertiaryFixedVariant = a(target.onTertiaryFixedVariant, "otfv"),
    )
}

internal val ThemeAccent.displayName: String
    get() = when (this) {
        ThemeAccent.GREEN -> "松绿"
        ThemeAccent.BLUE -> "海蓝"
        ThemeAccent.CLAY -> "陶土"
        ThemeAccent.ROSE -> "茜粉"
        ThemeAccent.AMBER -> "琥珀"
        ThemeAccent.VIOLET -> "藤紫"
    }

internal val PaletteStyle.displayName: String
    get() = when (this) {
        PaletteStyle.TONAL_SPOT -> "柔彩"
        PaletteStyle.VIBRANT -> "鲜明"
        PaletteStyle.RAINBOW -> "净白"
        PaletteStyle.NEUTRAL -> "雾彩"
        PaletteStyle.EXPRESSIVE -> "撞色"
    }

internal val PaletteStyle.englishName: String
    get() = when (this) {
        PaletteStyle.TONAL_SPOT -> "Tonal Spot"
        PaletteStyle.VIBRANT -> "Vibrant"
        PaletteStyle.RAINBOW -> "Rainbow"
        PaletteStyle.NEUTRAL -> "Neutral"
        PaletteStyle.EXPRESSIVE -> "Expressive"
    }

internal val PaletteStyle.hint: String
    get() = when (this) {
        PaletteStyle.TONAL_SPOT -> "主色忠于种子"
        PaletteStyle.VIBRANT -> "高彩鲜亮"
        PaletteStyle.RAINBOW -> "中性柔白画布"
        PaletteStyle.NEUTRAL -> "低饱和灰调"
        PaletteStyle.EXPRESSIVE -> "主色对比偏移"
    }

