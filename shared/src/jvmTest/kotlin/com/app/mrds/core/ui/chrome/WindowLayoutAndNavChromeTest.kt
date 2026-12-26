package com.app.mrds.core.ui.chrome

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.window.core.layout.WindowSizeClass
import com.app.mrds.core.ui.adaptive.AdaptiveNavShell
import com.app.mrds.core.ui.adaptive.NavRailWidth
import com.app.mrds.core.ui.adaptive.TopDestination
import com.app.mrds.core.ui.adaptive.WidthBucket
import com.app.mrds.core.ui.adaptive.WindowLayout
import com.app.mrds.core.ui.adaptive.widthBucketFor
import com.app.mrds.core.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WindowLayoutAndNavChromeTest {
    @Test
    fun fiveWidthBucketsUseOfficialWindowSizeClassBoundaries() {
        val medium = WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND
        val expanded = WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND
        val large = WindowSizeClass.WIDTH_DP_LARGE_LOWER_BOUND
        val extraLarge = WindowSizeClass.WIDTH_DP_EXTRA_LARGE_LOWER_BOUND

        assertEquals(WidthBucket.COMPACT, widthBucketFor(medium - 1))
        assertEquals(WidthBucket.MEDIUM, widthBucketFor(medium))
        assertEquals(WidthBucket.MEDIUM, widthBucketFor(expanded - 1))
        assertEquals(WidthBucket.EXPANDED, widthBucketFor(expanded))
        assertEquals(WidthBucket.EXPANDED, widthBucketFor(large - 1))
        assertEquals(WidthBucket.LARGE, widthBucketFor(large))
        assertEquals(WidthBucket.LARGE, widthBucketFor(extraLarge - 1))
        assertEquals(WidthBucket.EXTRA_LARGE, widthBucketFor(extraLarge))

        assertEquals(false, WindowLayout(WidthBucket.COMPACT, 400).showNavigationRail)
        assertTrue(WindowLayout(WidthBucket.MEDIUM, 700).showNavigationRail)
        assertTrue(WindowLayout(WidthBucket.EXTRA_LARGE, 1680).showNavigationRail)
        assertEquals(1680 - NavRailWidth.value.toInt(), WindowLayout(WidthBucket.EXTRA_LARGE, 1680).contentWidthDp)
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun compactShortBarDistributesAllThreeItemsInsideWindowAndRailStacksVertically() = runBlocking {
        withContext(Dispatchers.Main) {
            for (compact in listOf(true, false)) {
                val width = if (compact) 400 else 700
                val scene = ImageComposeScene(width, 800, coroutineContext = Dispatchers.Main) {
                    AppTheme(dynamicColor = false) {
                        AdaptiveNavShell(
                            layout = WindowLayout(if (compact) WidthBucket.COMPACT else WidthBucket.MEDIUM, width),
                            currentDestination = TopDestination.FEED,
                            showPrimaryNavigation = true,
                            floatingNavBar = false,
                            downloadBadgeCount = 0,
                            onSelectDestination = {},
                        ) { _ -> Box(Modifier.fillMaxSize()) }
                    }
                }
                try {
                    repeat(8) { frame ->
                        delay(50)
                        scene.render((frame + 1) * 120_000_000L).close()
                    }
                    val root = scene.semanticsOwners.first().rootSemanticsNode
                    val items = listOf("首页", "下载", "我的").map { label ->
                        val node = findNodeWithText(root, label) ?: error("Missing $label in chrome")
                        clickableAncestor(node) ?: node
                    }
                    for ((i, item) in items.withIndex()) {
                        val b = item.boundsInRoot
                        assertTrue(b.width >= 40f && b.height >= 48f, "Item $i collapsed: $b")
                        assertTrue(b.left >= -0.5f && b.right <= width + 0.5f, "Item $i outside window: $b")
                        if (i > 0) {
                            val prev = items[i - 1].boundsInRoot
                            if (compact) assertTrue(b.left >= prev.right - 1f, "Bar items overlap: $prev vs $b")
                            else assertTrue(b.top >= prev.bottom - 1f, "Rail items overlap: $prev vs $b")
                        }
                    }
                    if (compact) {
                        assertTrue(items.first().boundsInRoot.width < width.toFloat(), "First item must not take whole bar width: ${items.first().boundsInRoot}")
                    } else {
                        for (item in items) {
                            assertTrue(item.boundsInRoot.right <= NavRailWidth.value + 1f, "Rail item wider than rail: ${item.boundsInRoot}")
                        }
                    }
                } finally {
                    scene.close()
                }
            }
        }
    }

    private fun findNodeWithText(node: SemanticsNode, label: String): SemanticsNode? {
        if (SemanticsProperties.Text in node.config &&
            node.config[SemanticsProperties.Text].any { it.text == label }
        ) {
            return node
        }
        for (child in node.children) {
            findNodeWithText(child, label)?.let { return it }
        }
        return null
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
