package com.app.mrds

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import java.util.prefs.Preferences
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.withContext

/**
 * 桌面入口：默认 1360×888，记住上次窗口尺寸和最大化状态；最小恢复尺寸限制在 360×480 以上。
 * 只持久化尺寸与最大化标志，不持久化屏幕坐标，避免拔掉外接显示器后窗口恢复到屏外。
 */
@OptIn(kotlinx.coroutines.FlowPreview::class)
fun main() = application {
    val preferences = remember { Preferences.userRoot().node("com/app/mrds/desktop-window") }
    val initialWidth = remember { preferences.getInt("widthDp", 1360).coerceIn(360, 4000) }
    val initialHeight = remember { preferences.getInt("heightDp", 888).coerceIn(480, 4000) }
    val initialMaximized = remember { preferences.getBoolean("maximized", false) }
    val windowState = rememberWindowState(
        placement = if (initialMaximized) WindowPlacement.Maximized else WindowPlacement.Floating,
        size = DpSize(initialWidth.dp, initialHeight.dp),
    )

    LaunchedEffect(windowState, preferences) {
        combine(
            snapshotFlow { windowState.size.width.value },
            snapshotFlow { windowState.size.height.value },
            snapshotFlow { windowState.placement },
        ) { width, height, placement -> Triple(width, height, placement) }
            .debounce(400L)
            .collect { (width, height, placement) ->
                withContext(Dispatchers.IO) {
                    runCatching {
                        val maximized = placement == WindowPlacement.Maximized
                        if (!maximized) {
                            preferences.putInt("widthDp", width.roundToInt())
                            preferences.putInt("heightDp", height.roundToInt())
                        }
                        preferences.putBoolean("maximized", maximized)
                        preferences.flush()
                    }
                }
            }
    }

    Window(
        onCloseRequest = ::exitApplication,
        title = "Mrds",
        state = windowState,
    ) {
        App()
    }
}
