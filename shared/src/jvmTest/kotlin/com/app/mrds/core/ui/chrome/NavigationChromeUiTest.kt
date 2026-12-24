package com.app.mrds.core.ui.chrome

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import com.app.mrds.core.SemanticsQuery
import com.app.mrds.core.ui.adaptive.AdaptiveNavShell
import com.app.mrds.core.ui.adaptive.TopDestination
import com.app.mrds.core.ui.adaptive.WidthBucket
import com.app.mrds.core.ui.adaptive.WindowLayout
import com.app.mrds.core.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class NavigationChromeUiTest {
    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun compactBottomBarExposesSingleLabelsAndDispatches() = runBlocking {
        withContext(Dispatchers.Main) {
            val selectedTabs = mutableListOf<TopDestination>()
            val scene = ImageComposeScene(400, 872, coroutineContext = Dispatchers.Main) {
                AppTheme(dynamicColor = false) {
                    AdaptiveNavShell(
                        layout = WindowLayout(WidthBucket.COMPACT, 400),
                        currentDestination = TopDestination.FEED,
                        showPrimaryNavigation = true,
                        floatingNavBar = false,
                        downloadBadgeCount = 3,
                        onSelectDestination = { selectedTabs += it },
                    ) { _ ->
                        Box(Modifier.fillMaxSize())
                    }
                }
            }
            try {
                val root = awaitLabels(scene, "首页", "下载", "我的")
                val descriptions = collectContentDescriptions(root)
                for (label in listOf("首页", "下载", "我的")) {
                    assertFalse(label in descriptions, "Icon and text must not duplicate contentDescription for $label")
                }
                assertEquals(true, ancestorSelected(assertNotNull(SemanticsQuery.findByText(root, "首页"))))
                assertEquals(false, ancestorSelected(assertNotNull(SemanticsQuery.findByText(root, "我的"))))

                assertTrue(SemanticsQuery.click(assertNotNull(SemanticsQuery.findByText(root, "下载"))))
                assertTrue(SemanticsQuery.click(assertNotNull(SemanticsQuery.findByText(root, "我的"))))
                assertEquals(listOf(TopDestination.DOWNLOAD, TopDestination.PROFILE), selectedTabs)
            } finally {
                scene.close()
            }
        }
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun mediumOfficialRailKeeps82dpWidthAndDispatches() = runBlocking {
        withContext(Dispatchers.Main) {
            val selectedTabs = mutableListOf<TopDestination>()
            val scene = ImageComposeScene(700, 800, coroutineContext = Dispatchers.Main) {
                AppTheme(dynamicColor = false) {
                    AdaptiveNavShell(
                        layout = WindowLayout(WidthBucket.MEDIUM, 700),
                        currentDestination = TopDestination.DOWNLOAD,
                        showPrimaryNavigation = true,
                        floatingNavBar = false,
                        downloadBadgeCount = 5,
                        onSelectDestination = { selectedTabs += it },
                    ) { _ ->
                        Box(Modifier.fillMaxSize())
                    }
                }
            }
            try {
                val root = awaitLabels(scene, "首页", "下载", "我的")
                val homeText = assertNotNull(SemanticsQuery.findByText(root, "首页"))
                val homeItem = assertNotNull(clickableAncestor(homeText))
                assertTrue(homeItem.boundsInRoot.width <= 83f, "Rail item should stay inside 82dp rail: ${homeItem.boundsInRoot}")
                assertTrue(homeItem.boundsInRoot.top >= 19f, "Rail item should sit below status bar and 20dp spacer: ${homeItem.boundsInRoot}")

                assertEquals(true, ancestorSelected(assertNotNull(SemanticsQuery.findByText(root, "下载"))))
                assertTrue(SemanticsQuery.click(assertNotNull(SemanticsQuery.findByText(root, "我的"))))
                assertEquals(listOf(TopDestination.PROFILE), selectedTabs)
            } finally {
                scene.close()
            }
        }
    }

    private suspend fun awaitLabels(scene: ImageComposeScene, vararg labels: String): SemanticsNode {
        var found: SemanticsNode? = null
        for (frame in 0 until 12) {
            scene.render((frame + 1) * 100_000_000L).close()
            val candidate = scene.semanticsOwners.firstOrNull()?.rootSemanticsNode
            if (candidate != null && labels.all { SemanticsQuery.findByText(candidate, it) != null }) {
                found = candidate
            }
            if (found != null) break
            delay(30)
        }
        return assertNotNull(found, "Navigation labels did not compose: ${labels.joinToString()}")
    }

    private fun clickableAncestor(node: SemanticsNode): SemanticsNode? {
        var current: SemanticsNode? = node
        while (current != null) {
            if (SemanticsActions.OnClick in current.config) return current
            current = current.parent
        }
        return null
    }

    private fun ancestorSelected(node: SemanticsNode): Boolean? {
        var current: SemanticsNode? = node
        while (current != null) {
            if (SemanticsProperties.Selected in current.config) return current.config[SemanticsProperties.Selected]
            current = current.parent
        }
        return null
    }

    private fun collectContentDescriptions(node: SemanticsNode): List<String> {
        val own = if (SemanticsProperties.ContentDescription in node.config) {
            node.config[SemanticsProperties.ContentDescription]
        } else {
            emptyList()
        }
        return own + node.children.flatMap(::collectContentDescriptions)
    }
}
