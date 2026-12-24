package com.app.mrds.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import com.app.mrds.core.SemanticsQuery
import com.app.mrds.core.ui.icon.AppIcons
import com.app.mrds.core.ui.theme.AppTheme
import com.app.mrds.feature.settings.presentation.SettingLinkRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SettingLinkRowTest {
    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun allNavigationRowsDispatchAndExposeAtLeast48dpTouchHeight() = runBlocking {
        val clicked = mutableListOf<String>()
        withContext(Dispatchers.Main) {
            val scene = ImageComposeScene(600, 520, coroutineContext = Dispatchers.Main) {
                AppTheme(dynamicColor = false) {
                    Column {
                        SettingLinkRow("浏览与阅读", "字号、行宽与长图缩放", { clicked.add("reading") }, icon = AppIcons.Pages)
                        SettingLinkRow("管理存储", "317 MB 已下载", { clicked.add("storage") }, icon = AppIcons.Storage)
                        SettingLinkRow("开源许可", "Material Symbols Rounded、开源组件", { clicked.add("license") }, icon = AppIcons.Description)
                        SettingLinkRow("本地数据说明", "", { clicked.add("privacy") }, icon = AppIcons.Person)
                        SettingLinkRow("已下载内容", "4 项 · 317 MB") { clicked.add("value-row") }
                    }
                }
            }
            try {
                var root: SemanticsNode? = null
                for (frameIndex in 0 until 8) {
                    scene.render((frameIndex + 1) * 100_000_000L).close()
                    val candidate = scene.semanticsOwners.firstOrNull()?.rootSemanticsNode
                    if (candidate != null && SemanticsQuery.findByText(candidate, "开源许可") != null) {
                        root = candidate
                    }
                    if (root != null) break
                    delay(20)
                }
                val currentRoot = root ?: error("Settings rows did not compose")
                val expectations = listOf(
                    "浏览与阅读" to "reading",
                    "管理存储" to "storage",
                    "开源许可" to "license",
                    "本地数据说明" to "privacy",
                    "已下载内容" to "value-row",
                )
                for ((text, expectedKey) in expectations) {
                    val textNode = SemanticsQuery.findByText(currentRoot, text) ?: error("Missing row text $text")
                    val clickNode = clickableAncestor(textNode) ?: error("Missing clickable ancestor for $text")
                    assertTrue(
                        clickNode.boundsInRoot.height >= 48f,
                        "Row touch height below 48dp for $text: ${clickNode.boundsInRoot.height}",
                    )
                    assertTrue(SemanticsQuery.click(textNode), "Click failed for $text")
                    assertEquals(expectedKey, clicked.lastOrNull(), "Wrong callback for $text")
                }
            } finally {
                scene.close()
            }
        }
    }

    private fun clickableAncestor(node: SemanticsNode): SemanticsNode? {
        var current: SemanticsNode? = node
        while (current != null) {
            if (SemanticsActions.OnClick in current.config) return current
            current = current.parent
        }
        return null
    }
}
