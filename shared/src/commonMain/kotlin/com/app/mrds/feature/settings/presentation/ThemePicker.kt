package com.app.mrds.feature.settings.presentation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.mrds.core.model.ThemeAccent
import com.app.mrds.core.model.ThemeMode
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons
import com.app.mrds.core.ui.theme.AppShapeTokens
import com.app.mrds.core.ui.theme.appColorScheme

/**
 * 外观页的「主题模式」三张预览卡（设计：宽 135dp 高，手机 94dp 高）。
 * 卡片用 appColorScheme(..., accent) 的真实配色绘制，不是静态示意图。
 */
@Composable
internal fun ThemePicker(
    selected: ThemeMode,
    dynamicColor: Boolean,
    amoledBlack: Boolean,
    onSelect: (ThemeMode) -> Unit,
    accent: ThemeAccent = ThemeAccent.GREEN,
    compact: Boolean = false,
) {
    val light = appColorScheme(false, dynamicColor, amoledBlack, accent = accent)
    val dark = appColorScheme(true, dynamicColor, amoledBlack, accent = accent)
    val colors = MaterialTheme.colorScheme
    val cardShape = AppShapeTokens.card

    Row(
        Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 18.dp),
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
                            AppIcons.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(if (compact) 17.dp else 19.dp),
                            tint = colors.primary,
                        )
                    }
                    Text(
                        text = when (mode) {
                            ThemeMode.SYSTEM -> "跟随系统"
                            ThemeMode.LIGHT -> "浅色"
                            ThemeMode.DARK -> "深色"
                        },
                        fontSize = if (compact) 14.sp else 15.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active) colors.primary else colors.onSurfaceVariant,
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
    // 预览里的“文章纸面”
    drawRoundRect(
        color = scheme.surface,
        topLeft = Offset(w * 0.16f, h * 0.12f),
        size = Size(w * 0.68f, h * 1.2f),
        cornerRadius = CornerRadius(10.dp.toPx()),
    )
    // 标题墨条
    drawRoundRect(
        color = scheme.onSurface,
        topLeft = Offset(w * 0.23f, h * 0.27f),
        size = Size(w * 0.24f, h * 0.08f),
        cornerRadius = CornerRadius(5.dp.toPx()),
    )
    // 主色块
    drawRoundRect(
        color = scheme.primary.copy(alpha = 0.62f),
        topLeft = Offset(w * 0.23f, h * 0.45f),
        size = Size(w * 0.54f, h * 0.25f),
        cornerRadius = CornerRadius(4.dp.toPx()),
    )
    // 底部灰色横线
    drawRoundRect(
        color = scheme.onSurfaceVariant.copy(alpha = 0.42f),
        topLeft = Offset(w * 0.23f, h * 0.79f),
        size = Size(w * 0.44f, h * 0.05f),
        cornerRadius = CornerRadius(3.dp.toPx()),
    )
}


/** 「主题色」三个圆选择：松绿 / 海蓝 / 陶土。 */
@Composable
internal fun ThemeAccentPicker(
    selected: ThemeAccent,
    onSelect: (ThemeAccent) -> Unit,
    compact: Boolean = false,
) {
    Row(
        Modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 22.dp else 34.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ThemeAccent.entries.forEach { accent ->
            val active = accent == selected
            val swatch = appColorScheme(
                darkTheme = false,
                dynamicColor = false,
                amoledBlack = false,
                accent = accent,
            ).primary
            Row(
                Modifier
                    .selectable(selected = active, role = Role.RadioButton, onClick = { onSelect(accent) })
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 10.dp),
            ) {
                Box(
                    Modifier.size(if (compact) 39.dp else 43.dp).clip(CircleShape).background(swatch),
                    contentAlignment = Alignment.Center,
                ) {
                    if (active) {
                        AppIcon(
                            AppIcons.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(if (compact) 21.dp else 23.dp),
                            tint = Color.White,
                        )
                    }
                }
                Text(
                    text = when (accent) {
                        ThemeAccent.GREEN -> "松绿"
                        ThemeAccent.BLUE -> "海蓝"
                        ThemeAccent.CLAY -> "陶土"
                    },
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                )
            }
        }
    }
}
