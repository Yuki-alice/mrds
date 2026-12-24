package com.app.mrds.feature.download

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import com.app.mrds.core.SemanticsQuery
import com.app.mrds.core.ui.theme.AppTheme
import com.app.mrds.feature.download.presentation.DownloadTabsRow
import com.app.mrds.feature.download.presentation.DownloadTopTab
import com.app.mrds.feature.download.presentation.FilterPill
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DownloadFilterUiTest {
    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun filterChipsAndTabsExposeSelectedSemanticsAndDispatch() = runBlocking {
        withContext(Dispatchers.Main) {
            var videoClicked = false
            var selectedTab: DownloadTopTab? = null
            val scene = ImageComposeScene(400, 300, coroutineContext = Dispatchers.Main) {
                AppTheme(dynamicColor = false) {
                    Column {
                        FilterPill("全部", selected = true) {}
                        FilterPill("视频", selected = false) { videoClicked = true }
                        DownloadTabsRow(
                            activeTab = DownloadTopTab.DOWNLOADED,
                            downloadedCount = 4,
                            activeCount = 2,
                            compact = true,
                            onSelect = { selectedTab = it },
                        )
                    }
                }
            }
            try {
                var root: SemanticsNode? = null
                for (frame in 0 until 10) {
                    scene.render((frame + 1) * 100_000_000L).close()
                    val candidate = scene.semanticsOwners.firstOrNull()?.rootSemanticsNode
                    if (candidate != null && SemanticsQuery.findByText(candidate, "下载中") != null) {
                        root = candidate
                    }
                    if (root != null) break
                    delay(30)
                }
                val currentRoot = assertNotNull(root, "Download filter chrome did not compose")

                val videoChip = assertNotNull(SemanticsQuery.findByText(currentRoot, "视频"))
                assertTrue(SemanticsQuery.click(videoChip))
                assertTrue(videoClicked, "FilterPill click should invoke onClick")

                val downloadedLabel = assertNotNull(SemanticsQuery.findByText(currentRoot, "已下载"))
                val activeLabel = assertNotNull(SemanticsQuery.findByText(currentRoot, "下载中"))
                assertEquals(true, ancestorSelected(downloadedLabel))
                assertEquals(false, ancestorSelected(activeLabel))
                assertTrue(hasRoleTab(downloadedLabel), "Tabs row should expose Role.Tab")

                assertTrue(SemanticsQuery.click(activeLabel))
                assertEquals(DownloadTopTab.ACTIVE, selectedTab)
            } finally {
                scene.close()
            }
        }
    }

    private fun ancestorSelected(node: SemanticsNode): Boolean? {
        var current: SemanticsNode? = node
        while (current != null) {
            if (SemanticsProperties.Selected in current.config) return current.config[SemanticsProperties.Selected]
            current = current.parent
        }
        return null
    }

    private fun hasRoleTab(node: SemanticsNode): Boolean {
        var current: SemanticsNode? = node
        while (current != null) {
            if (SemanticsProperties.Role in current.config) {
                if (current.config[SemanticsProperties.Role] == androidx.compose.ui.semantics.Role.Tab) return true
            }
            current = current.parent
        }
        return false
    }
}
