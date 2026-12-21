package com.app.mrds.core.ui.theme

import androidx.compose.ui.text.font.FontFamily

/**
 * 阅读标题的衬线字体（定稿 `.serif h2/h4`：Noto Serif SC / 宋体）。
 * 各平台各自解析系统里可用的中文衬线字体，缺失时回退到系统默认衬线族。
 */
internal expect val ReadingSerif: FontFamily

internal expect val InterfaceSans: FontFamily
