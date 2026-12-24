package com.app.mrds.feature.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.dp
import com.app.mrds.core.SemanticsQuery
import com.app.mrds.core.ui.theme.AppTheme
import com.app.mrds.feature.settings.presentation.SettingChoiceGroup
import com.app.mrds.feature.settings.presentation.shouldStackSettingChoiceLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SettingsChoiceGroupTest {
    @Test
    fun labelStacksInCompactOrNarrowRowsOnly() {
        assertTrue(shouldStackSettingChoiceLabel(compact = true, availableWidthDp = 800.dp))
        assertTrue(shouldStackSettingChoiceLabel(compact = false, availableWidthDp = 352.dp))
        assertTrue(shouldStackSettingChoiceLabel(compact = false, availableWidthDp = 519.9.dp))
        assertFalse(shouldStackSettingChoiceLabel(compact = false, availableWidthDp = 520.dp))
        assertFalse(shouldStackSettingChoiceLabel(compact = false, availableWidthDp = 680.dp))
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun narrowSegmentedGroupFitsWidthAndDispatchesWithoutCheckLabels() = runBlocking {
        withContext(Dispatchers.Main) {
            val chosen = mutableListOf<Int>()
            val scene = ImageComposeScene(360, 200, coroutineContext = Dispatchers.Main) {
                AppTheme(dynamicColor = false) {
                    Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                        SettingChoiceGroup(
                            options = listOf(600 to "600 dp", 640 to "640 dp", 680 to "680 dp", 720 to "720 dp"),
                            selected = 640,
                            onSelect = { chosen += it },
                        )
                    }
                }
            }
            try {
                var root: SemanticsNode? = null
                for (frame in 0 until 10) {
                    scene.render((frame + 1) * 100_000_000L).close()
                    val candidate = scene.semanticsOwners.firstOrNull()?.rootSemanticsNode
                    if (candidate != null && SemanticsQuery.findByText(candidate, "720 dp") != null) {
                        root = candidate
                    }
                    if (root != null) break
                    delay(30)
                }
                val currentRoot = assertNotNull(root, "Segmented group did not compose")
                for (label in listOf("600 dp", "640 dp", "680 dp", "720 dp")) {
                    val textNode = assertNotNull(SemanticsQuery.findByText(currentRoot, label))
                    val clickable = assertNotNull(clickableAncestor(textNode), "Missing clickable ancestor for $label")
                    assertTrue(clickable.boundsInRoot.right <= 360f + 1f, "$label overflows 360dp width: ${clickable.boundsInRoot}")
                }
                assertFalse("✓" in SemanticsQuery.texts(currentRoot))

                val selectedNode = assertNotNull(SemanticsQuery.findByText(currentRoot, "640 dp"))
                val selectedFlag = ancestorProperty(selectedNode, SemanticsProperties.Selected)
                assertEquals(true, selectedFlag, "Selected segment should expose Selected=true")

                val target = assertNotNull(SemanticsQuery.findByText(currentRoot, "720 dp"))
                assertTrue(SemanticsQuery.click(target))
                assertEquals(listOf(720), chosen)
            } finally {
                scene.close()
            }
        }
    }

    private fun clickableAncestor(node: SemanticsNode): SemanticsNode? {
        var current: SemanticsNode? = node
        while (current != null) {
            if (androidx.compose.ui.semantics.SemanticsActions.OnClick in current.config) return current
            current = current.parent
        }
        return null
    }

    private fun ancestorProperty(node: SemanticsNode, key: androidx.compose.ui.semantics.SemanticsPropertyKey<Boolean>): Boolean? {
        var current: SemanticsNode? = node
        while (current != null) {
            if (key in current.config) return current.config[key]
            current = current.parent
        }
        return null
    }
}
