package com.app.mrds.feature.settings.presentation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.app.mrds.core.model.PaletteStyle
import com.app.mrds.core.model.ThemeAccent
import com.app.mrds.core.model.ThemeMode
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons
import com.app.mrds.core.ui.theme.AppShapeTokens
import com.app.mrds.core.ui.theme.appColorScheme
import com.app.mrds.core.ui.theme.displayName
import com.app.mrds.core.ui.theme.englishName
import com.app.mrds.core.ui.theme.hint

/**
 * 外观页的「主题模式」三张预览卡：使用当前主题色、调色板与阅读底色实时计算的真实 scheme 绘制。
 */
@Composable
internal fun ThemePicker(
    selected: ThemeMode,
    dynamicColor: Boolean,
    amoledBlack: Boolean,
    onSelect: (ThemeMode) -> Unit,
    accent: ThemeAccent = ThemeAccent.GREEN,
    paletteStyle: PaletteStyle = PaletteStyle.TONAL_SPOT,
    compact: Boolean = false,
) {
    val light = appColorScheme(
        darkTheme = false,
        dynamicColor = dynamicColor,
        amoledBlack = amoledBlack,
        accent = accent,
        paletteStyle = paletteStyle,
    )
    val dark = appColorScheme(
        darkTheme = true,
        dynamicColor = dynamicColor,
        amoledBlack = amoledBlack,
        accent = accent,
        paletteStyle = paletteStyle,
    )
    val colors = MaterialTheme.colorScheme
    val cardShape = AppShapeTokens.card

    Row(
        Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 18.dp),
    ) {
        ThemeMode.entries.forEach { mode ->
            val active = selected == mode
            Column(
                Modifier
                    .weight(1f)
                    .selectable(selected = active, role = Role.RadioButton, onClick = { onSelect(mode) })
                    .padding(vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(if (compact) 94.dp else 135.dp)
                        .clip(cardShape)
                        .then(
                            if (active) {
                                Modifier.border(2.dp, colors.primary, cardShape)
                            } else {
                                Modifier.border(1.dp, colors.outlineVariant, cardShape)
                            },
                        ),
                ) {
                    ThemePreviewCard(mode = mode, light = light, dark = dark)
                }
                Spacer(Modifier.height(if (compact) 8.dp else 10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (active) {
                        AppIcon(
                            AppIcons.Check,
                            contentDescription = null,
                            modifier = Modifier.size(if (compact) 16.dp else 18.dp),
                            tint = colors.primary,
                        )
                    }
                    Text(
                        text = when (mode) {
                            ThemeMode.SYSTEM -> "跟随系统"
                            ThemeMode.LIGHT -> "浅色"
                            ThemeMode.DARK -> "深色"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active) colors.primary else colors.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemePreviewCard(mode: ThemeMode, light: ColorScheme, dark: ColorScheme) {
    Canvas(Modifier.fillMaxSize()) {
        when (mode) {
            ThemeMode.LIGHT -> drawThemeSample(light)
            ThemeMode.DARK -> drawThemeSample(dark)
            ThemeMode.SYSTEM -> {
                drawThemeSample(light)
                val diagonal = Path().apply {
                    moveTo(size.width * 0.68f, 0f)
                    lineTo(size.width, 0f)
                    lineTo(size.width, size.height)
                    lineTo(size.width * 0.36f, size.height)
                    close()
                }
                clipPath(diagonal) { drawThemeSample(dark) }
            }
        }
    }
}

private fun DrawScope.drawThemeSample(scheme: ColorScheme) {
    val w = size.width
    val h = size.height
    drawRect(scheme.surfaceContainerLow)
    drawRoundRect(
        color = scheme.surfaceContainerLowest,
        topLeft = Offset(w * 0.16f, h * 0.12f),
        size = Size(w * 0.68f, h * 1.2f),
        cornerRadius = CornerRadius(10.dp.toPx()),
    )
    drawRoundRect(
        color = scheme.onSurface,
        topLeft = Offset(w * 0.23f, h * 0.27f),
        size = Size(w * 0.24f, h * 0.08f),
        cornerRadius = CornerRadius(5.dp.toPx()),
    )
    drawRoundRect(
        color = scheme.primaryContainer,
        topLeft = Offset(w * 0.23f, h * 0.45f),
        size = Size(w * 0.54f, h * 0.25f),
        cornerRadius = CornerRadius(4.dp.toPx()),
    )
    drawRoundRect(
        color = scheme.outlineVariant,
        topLeft = Offset(w * 0.23f, h * 0.79f),
        size = Size(w * 0.44f, h * 0.05f),
        cornerRadius = CornerRadius(3.dp.toPx()),
    )
}

/** 「调色板」五张风格卡（3+2 网格）：柔彩 / 鲜明 / 净白 / 雾彩 / 撞色，色带取真实 scheme 色值。 */
@Composable
internal fun PaletteStylePicker(
    selected: PaletteStyle,
    accent: ThemeAccent,
    onSelect: (PaletteStyle) -> Unit,
    compact: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val cardShape = AppShapeTokens.card

    Column(
        Modifier.fillMaxWidth().selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp),
    ) {
        val perRow = if (compact) 3 else 5
        PaletteStyle.entries.chunked(perRow).forEach { rowStyles ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp),
            ) {
                rowStyles.forEach { style ->
                    val active = selected == style
                    val preview = appColorScheme(
                        darkTheme = false,
                        dynamicColor = false,
                        amoledBlack = false,
                        accent = accent,
                        paletteStyle = style,
                    )
                    val container = if (active) colors.surfaceContainerLow else colors.surfaceContainerLowest
                    Column(
                        Modifier
                            .weight(1f)
                            .heightIn(min = if (compact) 96.dp else 104.dp)
                            .clip(cardShape)
                            .background(container)
                            .then(
                                if (active) {
                                    Modifier.border(2.dp, colors.primary, cardShape)
                                } else {
                                    Modifier.border(1.dp, colors.outlineVariant, cardShape)
                                },
                            )
                            .selectable(selected = active, role = Role.RadioButton, onClick = { onSelect(style) })
                            .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Row(
                            Modifier.fillMaxWidth().height(if (compact) 24.dp else 30.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            val bandShape = RoundedCornerShape(6.dp)
                            Box(Modifier.weight(1f).fillMaxHeight().clip(bandShape).background(preview.primary))
                            Box(Modifier.weight(1f).fillMaxHeight().clip(bandShape).background(preview.primaryContainer))
                            Box(Modifier.weight(1f).fillMaxHeight().clip(bandShape).background(preview.tertiaryContainer))
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = style.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            color = colors.onSurface,
                            maxLines = 1,
                        )
                        Text(
                            text = style.hint,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (style == PaletteStyle.EXPRESSIVE && active) colors.primary else colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                repeat(perRow - rowStyles.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** 「主题色」六圆选择：松绿 / 海蓝 / 陶土 / 茜粉 / 琥珀 / 藤紫，色点显示当前调色板下的真实 primary。 */
@Composable
internal fun ThemeAccentPicker(
    selected: ThemeAccent,
    onSelect: (ThemeAccent) -> Unit,
    paletteStyle: PaletteStyle = PaletteStyle.TONAL_SPOT,
    compact: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val outerSize = if (compact) 40.dp else 44.dp

    Column(
        Modifier.fillMaxWidth().selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ThemeAccent.entries.chunked(3).forEach { rowAccents ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 16.dp),
            ) {
                rowAccents.forEach { accent ->
                    val active = accent == selected
                    val swatchScheme = appColorScheme(
                        darkTheme = false,
                        dynamicColor = false,
                        amoledBlack = false,
                        accent = accent,
                        paletteStyle = paletteStyle,
                    )
                    Row(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .selectable(selected = active, role = Role.RadioButton, onClick = { onSelect(accent) })
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            Modifier
                                .size(outerSize)
                                .then(if (active) Modifier.border(2.dp, colors.primary, CircleShape) else Modifier)
                                .padding(4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier.fillMaxSize().clip(CircleShape).background(swatchScheme.primary),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (active) {
                                    AppIcon(
                                        AppIcons.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                        tint = swatchScheme.onPrimary,
                                    )
                                }
                            }
                        }
                        Text(
                            text = accent.displayName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (active) colors.primary else colors.onSurface,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
