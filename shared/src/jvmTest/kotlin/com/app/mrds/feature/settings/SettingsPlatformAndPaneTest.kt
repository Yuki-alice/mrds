package com.app.mrds.feature.settings

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import com.app.mrds.core.SemanticsQuery
import com.app.mrds.core.model.AppPreferences
import com.app.mrds.core.model.NetworkMetrics
import com.app.mrds.core.ui.adaptive.WidthBucket
import com.app.mrds.core.ui.adaptive.WindowLayout
import com.app.mrds.core.ui.theme.AppTheme
import com.app.mrds.core.ui.theme.platformSupportsDynamicColor
import com.app.mrds.feature.download.presentation.downloadLeftPaneWidthDp
import com.app.mrds.feature.profile.presentation.profileDirectoryWidthDp
import com.app.mrds.feature.settings.presentation.SettingsScreen
import com.app.mrds.feature.settings.presentation.SettingsUiAction
import com.app.mrds.feature.settings.presentation.SettingsUiState
import com.app.mrds.feature.settings.navigation.SettingsSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SettingsPlatformAndPaneTest {
    @Test
    fun platformCapabilityAndPaneWidthRulesAreDeterministic() {
        assertFalse(platformSupportsDynamicColor, "JVM test host must report no wallpaper dynamic color")

        assertEquals(420, downloadLeftPaneWidthDp(900))
        assertEquals(422, downloadLeftPaneWidthDp(960))
        assertEquals(528, downloadLeftPaneWidthDp(1200))
        assertEquals(550, downloadLeftPaneWidthDp(1300))

        assertEquals(340, profileDirectoryWidthDp(900))
        assertEquals(340, profileDirectoryWidthDp(1059))
        assertEquals(395, profileDirectoryWidthDp(1060))
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun unsupportedDynamicColorSwitchIsDisabledUncheckedAndShowsReason(): Unit = runBlocking {
        val actions = mutableListOf<SettingsUiAction>()
        withContext(Dispatchers.Main) {
            val scene = ImageComposeScene(1360, 1600, coroutineContext = Dispatchers.Main) {
                AppTheme(dynamicColor = false) {
                    val snackbar = remember { SnackbarHostState() }
                    SettingsScreen(
                        state = SettingsUiState(
                            preferences = AppPreferences(dynamicColor = true),
                            selectedSection = SettingsSection.APPEARANCE,
                        ),
                        windowLayout = WindowLayout(WidthBucket.LARGE, widthDp = 1360),
                        snackbarHostState = snackbar,
                        onAction = { actions.add(it) },
                    )
                }
            }
            try {
                var root: SemanticsNode? = null
                for (frame in 0 until 12) {
                    scene.render((frame + 1) * 100_000_000L).close()
                    val candidate = scene.semanticsOwners.firstOrNull()?.rootSemanticsNode
                    if (candidate != null &&
                        SemanticsQuery.findByText(candidate, "仅 Android 12 及以上支持壁纸动态配色") != null
                    ) {
                        root = candidate
                        break
                    }
                    delay(25)
                }
                val currentRoot = assertNotNull(root, "Disabled dynamic color row did not compose")
                val reasonNode = assertNotNull(
                    SemanticsQuery.findByText(currentRoot, "仅 Android 12 及以上支持壁纸动态配色"),
                )
                assertEquals(ToggleableState.Off, toggleStateOf(reasonNode))

                // Compose may keep an inert OnClick node or let SemanticsQuery walk to an outer action;
                // the behavioral contract is that clicking a disabled row never dispatches a preference change.
                SemanticsQuery.click(reasonNode)

                for (action in actions) {
                    if (action is SettingsUiAction.UpdatePrefs) {
                        assertFalse(action.transform(AppPreferences(dynamicColor = false)).dynamicColor)
                    }
                }
                assertTrue(
                    actions.none { it is SettingsUiAction.UpdatePrefs },
                    "Disabled switch must not emit UpdatePrefs on click, got: $actions",
                )
            } finally {
                scene.close()
            }
        }
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun advancedNetworkMetricsCollapseByDefaultAndExpandOnDemand(): Unit = runBlocking {
        withContext(Dispatchers.Main) {
            val scene = ImageComposeScene(1360, 1500, coroutineContext = Dispatchers.Main) {
                AppTheme(dynamicColor = false) {
                    val snackbar = remember { SnackbarHostState() }
                    SettingsScreen(
                        state = SettingsUiState(
                            selectedSection = SettingsSection.NETWORK,
                            metrics = NetworkMetrics(requests = 42, hits = 17, staleHits = 5, joined = 3, discoveryMs = 120L),
                        ),
                        windowLayout = WindowLayout(WidthBucket.LARGE, widthDp = 1360),
                        snackbarHostState = snackbar,
                        onAction = {},
                    )
                }
            }
            try {
                var root: SemanticsNode? = null
                for (frame in 0 until 12) {
                    scene.render((frame + 1) * 100_000_000L).close()
                    val candidate = scene.semanticsOwners.firstOrNull()?.rootSemanticsNode
                    if (candidate != null && SemanticsQuery.findByText(candidate, "高级网络诊断") != null) {
                        root = candidate
                        break
                    }
                    delay(25)
                }
                val initialRoot = assertNotNull(root, "Network settings did not compose")
                assertNotNull(SemanticsQuery.findByText(initialRoot, "连接状态"))
                assertNotNull(SemanticsQuery.findByText(initialRoot, "站点线路"))
                assertEquals(null, SemanticsQuery.findByText(initialRoot, "请求合并"))
                assertEquals(null, SemanticsQuery.findByText(initialRoot, "缓存命中"))

                val expandLabel = assertNotNull(SemanticsQuery.findByText(initialRoot, "高级网络诊断"))
                assertTrue(SemanticsQuery.click(expandLabel), "Expand metrics row should be clickable")
                scene.render(2_000_000_000L).close()
                scene.render(2_200_000_000L).close()

                val expandedRoot = scene.semanticsOwners.first().rootSemanticsNode
                assertNotNull(SemanticsQuery.findByText(expandedRoot, "收起高级诊断"))
                assertNotNull(SemanticsQuery.findByText(expandedRoot, "请求合并"))
                assertNotNull(SemanticsQuery.findByText(expandedRoot, "缓存命中"))
                assertNotNull(SemanticsQuery.findByText(expandedRoot, "站点线路"))
            } finally {
                scene.close()
            }
        }
    }

    private fun toggleStateOf(node: SemanticsNode): ToggleableState? {
        var current: SemanticsNode? = node
        while (current != null) {
            if (SemanticsProperties.ToggleableState in current.config) {
                return current.config[SemanticsProperties.ToggleableState]
            }
            current = current.parent
        }
        return null
    }
}
