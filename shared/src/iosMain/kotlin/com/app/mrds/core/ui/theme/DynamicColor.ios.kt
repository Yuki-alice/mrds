package com.app.mrds.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable

internal actual val platformSupportsDynamicColor: Boolean
    get() = false

@Composable
internal actual fun platformDynamicColorScheme(darkTheme: Boolean): ColorScheme? = null
