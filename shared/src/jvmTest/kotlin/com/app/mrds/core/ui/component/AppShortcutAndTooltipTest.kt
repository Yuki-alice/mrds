package com.app.mrds.core.ui.component

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.IconButton
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsNode
import com.app.mrds.core.SemanticsQuery
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons
import com.app.mrds.core.ui.theme.AppTheme
import com.app.mrds.core.ui.component.media.galleryKeyDirection
import com.app.mrds.core.ui.component.media.playerKeyActionFor
import com.app.mrds.core.ui.component.media.PlayerKeyAction
import com.app.mrds.core.ui.component.media.seekTargetWithin
import com.app.mrds.navigation.GlobalShortcutAction
import com.app.mrds.navigation.globalShortcutAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AppShortcutAndTooltipTest {
    @Test
    fun globalShortcutsOnlyConsumeModifiedCommandsAndNeverEscapeOrPlainTyping() {
        assertEquals(
            GlobalShortcutAction.OpenSearch,
            globalShortcutAction(Key.K, ctrl = true, meta = false, alt = false, shift = false),
        )
        assertEquals(
            GlobalShortcutAction.OpenSearch,
            globalShortcutAction(Key.F, ctrl = true, meta = false, alt = false, shift = false),
        )
        assertEquals(
            GlobalShortcutAction.OpenSearch,
            globalShortcutAction(Key.K, ctrl = false, meta = true, alt = false, shift = false),
        )
        assertEquals(
            GlobalShortcutAction.OpenSearch,
            globalShortcutAction(Key.F, ctrl = false, meta = true, alt = false, shift = false),
        )

        for (commandKey in listOf(true, false)) {
            val ctrl = commandKey
            val meta = !commandKey
            assertEquals(
                GlobalShortcutAction.SelectFeed,
                globalShortcutAction(Key.One, ctrl, meta, alt = false, shift = false),
            )
            assertEquals(
                GlobalShortcutAction.SelectDownload,
                globalShortcutAction(Key.Two, ctrl, meta, alt = false, shift = false),
            )
            assertEquals(
                GlobalShortcutAction.SelectProfile,
                globalShortcutAction(Key.Three, ctrl, meta, alt = false, shift = false),
            )
        }

        assertEquals(
            GlobalShortcutAction.NavigateBack,
            globalShortcutAction(Key.DirectionLeft, ctrl = false, meta = false, alt = true, shift = false),
        )

        // Plain typing / navigation keys must stay untouched for focused text fields.
        for (plainKey in listOf(Key.K, Key.F, Key.One, Key.Two, Key.Three, Key.Spacebar, Key.Enter, Key.Escape, Key.DirectionLeft)) {
            assertEquals(null, globalShortcutAction(plainKey, false, false, false, false))
        }
        // Escape is never global page Back, even with modifiers.
        assertEquals(null, globalShortcutAction(Key.Escape, true, false, false, false))
        assertEquals(null, globalShortcutAction(Key.Escape, false, true, false, false))
        // Modifier collisions (browser/editor chords) are not misclassified.
        assertEquals(null, globalShortcutAction(Key.K, ctrl = true, meta = false, alt = true, shift = false))
        assertEquals(null, globalShortcutAction(Key.DirectionLeft, ctrl = true, meta = false, alt = true, shift = false))
        assertEquals(null, globalShortcutAction(Key.DirectionLeft, ctrl = false, meta = true, alt = true, shift = false))
        assertEquals(null, globalShortcutAction(Key.K, ctrl = true, meta = false, alt = false, shift = true))
        assertEquals(null, globalShortcutAction(Key.One, ctrl = true, meta = false, alt = false, shift = true))
    }

    @Test
    fun playerAndGalleryKeyMappingsAndSeekClampingAreDeterministic() {
        assertEquals(PlayerKeyAction.TogglePlayPause, playerKeyActionFor(Key.Spacebar))
        assertEquals(PlayerKeyAction.TogglePlayPause, playerKeyActionFor(Key.K))
        assertEquals(PlayerKeyAction.SeekBack, playerKeyActionFor(Key.DirectionLeft))
        assertEquals(PlayerKeyAction.SeekForward, playerKeyActionFor(Key.DirectionRight))
        assertEquals(PlayerKeyAction.ToggleFullscreen, playerKeyActionFor(Key.F))
        assertEquals(PlayerKeyAction.ExitFullscreen, playerKeyActionFor(Key.Escape))
        assertEquals(null, playerKeyActionFor(Key.Enter))

        assertEquals(0L, seekTargetWithin(5_000L, -10_000L, 120_000L))
        assertEquals(120_000L, seekTargetWithin(118_000L, 10_000L, 120_000L))
        assertEquals(50_000L, seekTargetWithin(45_000L, 5_000L, 120_000L))
        assertEquals(0L, seekTargetWithin(5_000L, 10_000L, 0L))

        assertEquals(-1, galleryKeyDirection(Key.DirectionLeft))
        assertEquals(1, galleryKeyDirection(Key.DirectionRight))
        assertEquals(null, galleryKeyDirection(Key.Escape))
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun tooltipAndHandPointerKeepSingleControlSemanticsAndClickAction() = runBlocking {
        var normalClicks = 0
        var emptyLabelClicks = 0
        withContext(Dispatchers.Main) {
            val scene = ImageComposeScene(300, 160, coroutineContext = Dispatchers.Main) {
                AppTheme(dynamicColor = false) {
                    Row {
                        IconTooltip(label = "收藏") {
                            IconButton(
                                onClick = { normalClicks += 1 },
                                modifier = Modifier.handPointer(),
                            ) {
                                AppIcon(AppIcons.Bookmark, contentDescription = "收藏")
                            }
                        }
                        IconTooltip(label = "") {
                            IconButton(
                                onClick = { emptyLabelClicks += 1 },
                                modifier = Modifier.handPointer(enabled = false),
                            ) {
                                AppIcon(AppIcons.Schedule, contentDescription = "稍后看")
                            }
                        }
                    }
                }
            }
            try {
                var root: SemanticsNode? = null
                repeat(10) { frame ->
                    scene.render((frame + 1) * 100_000_000L).close()
                    root = scene.semanticsOwners.firstOrNull()?.rootSemanticsNode
                    val candidate = root
                    if (candidate != null && SemanticsQuery.findByDesc(candidate, "收藏") != null) return@repeat
                    delay(20)
                }
                val currentRoot = assertNotNull(root)
                assertEquals(1, countDesc(currentRoot, "收藏"), "Icon must appear once; hidden tooltip must not duplicate it")
                assertTrue(SemanticsQuery.texts(currentRoot).none { it == "收藏" }, "PlainTooltip text must not render before showing")
                assertTrue(SemanticsQuery.click(SemanticsQuery.findByDesc(currentRoot, "收藏")!!))
                assertEquals(1, normalClicks)
                assertTrue(SemanticsQuery.click(SemanticsQuery.findByDesc(currentRoot, "稍后看")!!))
                assertEquals(1, emptyLabelClicks)
            } finally {
                scene.close()
            }
        }
    }

    private fun countDesc(node: SemanticsNode, desc: String): Int {
        val own = if (SemanticsProperties.ContentDescription in node.config &&
            node.config[SemanticsProperties.ContentDescription].any { it == desc }
        ) 1 else 0
        return own + node.children.sumOf { countDesc(it, desc) }
    }
}
