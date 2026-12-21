package com.app.mrds.core.ui.theme

import androidx.compose.ui.text.font.FontFamily

/** iOS 没有 FontFamily(name) 构造；系统 serif 族的中文回退即宋体-简 (Songti SC)。 */
internal actual val ReadingSerif: FontFamily
    get() = FontFamily.Serif

internal actual val InterfaceSans: FontFamily
    get() = FontFamily.SansSerif
