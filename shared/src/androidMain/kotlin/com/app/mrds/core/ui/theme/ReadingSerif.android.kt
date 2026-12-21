package com.app.mrds.core.ui.theme

import androidx.compose.ui.text.font.FontFamily

/** Android 的系统 serif 族在中文字形上落到 Noto Serif CJK，与定稿的宋体标题一致。 */
internal actual val ReadingSerif: FontFamily
    get() = FontFamily.Serif

internal actual val InterfaceSans: FontFamily
    get() = FontFamily.SansSerif
