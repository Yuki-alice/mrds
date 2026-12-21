package com.app.mrds.core.ui.icon

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import mrds.shared.generated.resources.Res
import mrds.shared.generated.resources.material_symbols_rounded
import org.jetbrains.compose.resources.Font

private class SymbolRenderer(val family: FontFamily, val measurer: TextMeasurer)

private val LocalSymbols = staticCompositionLocalOf<SymbolRenderer?> { null }

@Composable
private fun rememberSymbols(): SymbolRenderer {
    val font = Font(Res.font.material_symbols_rounded)
    val measurer = rememberTextMeasurer(cacheSize = 96)
    return remember(font, measurer) { SymbolRenderer(FontFamily(font), measurer) }
}

@Composable
internal fun ProvideAppIcons(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalSymbols provides rememberSymbols(), content = content)
}

/** Size follows the icon slot in dp. Private glyph codes never enter the accessibility tree. */
@Composable
internal fun AppIcon(
    symbol: AppIcons,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    filled: Boolean = false,
) {
    val renderer = LocalSymbols.current ?: rememberSymbols()
    val label = contentDescription
    val semantics = if (label == null) Modifier else Modifier.semantics {
        this.contentDescription = label
        role = Role.Image
    }
    val glyph = if (filled) symbol.filledGlyph else symbol.glyph
    Spacer(
        modifier.size(24.dp).then(semantics).drawWithCache {
            val side = size.minDimension
            if (side <= 0f) return@drawWithCache onDrawBehind { }
            val layout = renderer.measurer.measure(
                text = glyph.toString(),
                style = TextStyle(fontFamily = renderer.family, fontSize = side.toSp()),
                density = this,
                layoutDirection = LayoutDirection.Ltr,
                maxLines = 1,
            )
            val origin = Offset((size.width - layout.size.width) / 2, (size.height - layout.size.height) / 2)
            onDrawBehind { drawText(layout, color = tint, topLeft = origin) }
        },
    )
}
