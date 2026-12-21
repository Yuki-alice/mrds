package com.app.mrds.core.ui.theme

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.FontFamily
import java.awt.GraphicsEnvironment

private val installedFonts by lazy {
    runCatching {
        GraphicsEnvironment.getLocalGraphicsEnvironment().availableFontFamilyNames.toSet()
    }.getOrDefault(emptySet())
}

@OptIn(ExperimentalTextApi::class)
private fun installedFamily(vararg names: String, fallback: FontFamily): FontFamily =
    names.firstOrNull { it in installedFonts }?.let { FontFamily(it) } ?: fallback

internal actual val InterfaceSans: FontFamily by lazy {
    installedFamily(
        "Noto Sans SC", "Noto Sans CJK SC", "Source Han Sans SC",
        "Microsoft YaHei UI", "Microsoft YaHei", "微软雅黑",
        fallback = FontFamily.SansSerif,
    )
}

internal actual val ReadingSerif: FontFamily by lazy {
    installedFamily(
        "Noto Serif SC", "Noto Serif CJK SC", "Source Han Serif SC",
        "Source Han Serif", "Songti SC", "STSong", "SimSun", "宋体",
        fallback = FontFamily.Serif,
    )
}
