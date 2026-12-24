package com.app.mrds.core.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Controlled semantic type slots for content rows and cards (MD3 sizes, no magic tracking). */
internal val Typography.feedFeaturedTitle: TextStyle
    get() = titleLarge.copy(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold)

internal val Typography.feedGridTitle: TextStyle
    get() = titleMedium.copy(fontWeight = FontWeight.Medium)

internal val Typography.feedListTitle: TextStyle
    get() = titleMedium.copy(fontWeight = FontWeight.Medium)

internal val Typography.feedWideListTitle: TextStyle
    get() = titleLarge.copy(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold)

internal val Typography.feedMeta: TextStyle
    get() = labelMedium.copy(fontWeight = FontWeight.Normal, letterSpacing = 0.sp)

/** Keep Material's scale, with a single UI face and natural spacing for Chinese labels. */
internal val AppTypography: Typography by lazy {
    val defaults = Typography()
    fun TextStyle.ui() = copy(fontFamily = InterfaceSans, letterSpacing = 0.sp)
    Typography(
        displayLarge = defaults.displayLarge.ui(),
        displayMedium = defaults.displayMedium.ui(),
        displaySmall = defaults.displaySmall.ui(),
        headlineLarge = defaults.headlineLarge.ui(),
        headlineMedium = defaults.headlineMedium.ui(),
        headlineSmall = defaults.headlineSmall.ui(),
        titleLarge = defaults.titleLarge.ui(),
        titleMedium = defaults.titleMedium.ui(),
        titleSmall = defaults.titleSmall.ui(),
        bodyLarge = defaults.bodyLarge.ui(),
        bodyMedium = defaults.bodyMedium.ui(),
        bodySmall = defaults.bodySmall.ui(),
        labelLarge = defaults.labelLarge.ui(),
        labelMedium = defaults.labelMedium.ui(),
        labelSmall = defaults.labelSmall.ui(),
    )
}

/** Used by both the real article and the live sample in Settings. */
internal fun TextStyle.readerBody(sizeSp: Int, compact: Boolean, focus: Boolean = false): TextStyle {
    val size = (if (compact) 16.5f else 17f) * (sizeSp.coerceIn(14, 24) / 16f)
    val leading = when {
        focus && compact -> 1.8f
        focus -> 1.78f
        compact -> 1.76f
        else -> 1.74f
    }
    return copy(fontSize = size.sp, lineHeight = (size * leading).sp, letterSpacing = 0.22.sp)
}
