package com.app.mrds.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable

/** True only where wallpaper-based system dynamic color can actually be resolved. */
internal expect val platformSupportsDynamicColor: Boolean

@Composable
internal expect fun platformDynamicColorScheme(darkTheme: Boolean): ColorScheme?
