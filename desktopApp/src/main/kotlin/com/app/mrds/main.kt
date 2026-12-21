package com.app.mrds

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

/**
 * 桌面入口：默认按定稿的 1360×888 逻辑尺寸打开，方便直接对照设计稿；
 * 窗口可以连续缩放，界面按真实宽度在手机/中窗/宽屏之间自适应。
 */
fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "Mrds",
        state = rememberWindowState(size = DpSize(1360.dp, 888.dp)),
    ) {
        App()
    }
}
