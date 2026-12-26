package com.app.mrds.design

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import coil3.PlatformContext
import com.app.mrds.core.LocalNode
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.AppPreferences
import com.app.mrds.core.model.FeedCardMode
import com.app.mrds.core.model.PaletteStyle
import com.app.mrds.core.model.ThemeAccent
import com.app.mrds.core.model.ThemeMode
import com.app.mrds.core.ui.adaptive.AdaptiveNavShell
import com.app.mrds.core.ui.adaptive.TopDestination
import com.app.mrds.core.ui.theme.AppTheme
import com.app.mrds.feature.detail.presentation.DetailScreen
import com.app.mrds.feature.settings.navigation.SettingsSection
import com.app.mrds.feature.settings.presentation.SettingsScreen
import com.app.mrds.feature.settings.presentation.SettingsUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.jetbrains.skia.EncodedImageFormat
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals

/** Renders representative 6-accent x 5-palette screens with real Compose components for visual inspection. */
@OptIn(ExperimentalComposeUiApi::class)
class PaletteShowcaseShotsTest {
    @Test
    fun renderRepresentativePaletteCombinations() = runBlocking {
        val out = Path.of("build", "palette-shots").toAbsolutePath()
        Files.createDirectories(out)
        out.toFile().listFiles()?.forEach { if (it.extension == "png") it.delete() }

        withContext(Dispatchers.Main) {
            val node = LocalNode()
            val covers = DesignSceneSupport.serveCovers(node)
            val loader = ArticleImageLoader(PlatformContext.INSTANCE, setOf(node.origin.toString()))
            try {
                covers.forEach { runCatching { loader.load(it, 960) } }

                shot(out.resolve("settings-default-green-tonal.png"), 1360, 1280, accent = ThemeAccent.GREEN, style = PaletteStyle.TONAL_SPOT) {
                    settingsAppearance(1360, prefs = AppPreferences(dynamicColor = false))
                }
                shot(out.resolve("settings-violet-vibrant.png"), 1360, 1280, accent = ThemeAccent.VIOLET, style = PaletteStyle.VIBRANT) {
                    settingsAppearance(
                        1360,
                        prefs = AppPreferences(accent = ThemeAccent.VIOLET, paletteStyle = PaletteStyle.VIBRANT, dynamicColor = false),
                    )
                }
                shot(out.resolve("settings-expressive-clay.png"), 1360, 1280, accent = ThemeAccent.CLAY, style = PaletteStyle.EXPRESSIVE) {
                    settingsAppearance(
                        1360,
                        prefs = AppPreferences(accent = ThemeAccent.CLAY, paletteStyle = PaletteStyle.EXPRESSIVE, dynamicColor = false),
                    )
                }
                shot(out.resolve("settings-compact-360-rainbow.png"), 360, 1300, accent = ThemeAccent.AMBER, style = PaletteStyle.RAINBOW) {
                    settingsAppearance(
                        360,
                        prefs = AppPreferences(accent = ThemeAccent.AMBER, paletteStyle = PaletteStyle.RAINBOW, dynamicColor = false),
                    )
                }

                shot(out.resolve("feed-green-tonal-light.png"), 400, 872, accent = ThemeAccent.GREEN, style = PaletteStyle.TONAL_SPOT) {
                    phoneShell { DesignSceneSupport.feedScreen(400, 1f, FeedCardMode.COMPACT, loader, covers) }
                }
                shot(out.resolve("feed-rose-vibrant-light.png"), 400, 872, accent = ThemeAccent.ROSE, style = PaletteStyle.VIBRANT) {
                    phoneShell { DesignSceneSupport.feedScreen(400, 1f, FeedCardMode.COMPACT, loader, covers) }
                }
                shot(out.resolve("feed-blue-rainbow-light.png"), 400, 872, accent = ThemeAccent.BLUE, style = PaletteStyle.RAINBOW) {
                    phoneShell { DesignSceneSupport.feedScreen(400, 1f, FeedCardMode.COMPACT, loader, covers) }
                }
                shot(out.resolve("feed-violet-vibrant-amoled.png"), 400, 872, accent = ThemeAccent.VIOLET, style = PaletteStyle.VIBRANT, amoled = true) {
                    phoneShell { DesignSceneSupport.feedScreen(400, 1f, FeedCardMode.COMPACT, loader, covers) }
                }

                shot(out.resolve("read-green-dark.png"), 400, 872, accent = ThemeAccent.GREEN, style = PaletteStyle.TONAL_SPOT, dark = true) {
                    readerPhone(loader, covers)
                }

                shot(out.resolve("wide-rose-vibrant-split.png"), 1360, 888, accent = ThemeAccent.ROSE, style = PaletteStyle.VIBRANT) {
                    DesignSceneSupport.splitScreen(1360, 1f, loader, covers, comments = false)
                }
                shot(out.resolve("wide-blue-expressive-dark.png"), 1360, 888, accent = ThemeAccent.BLUE, style = PaletteStyle.EXPRESSIVE, dark = true) {
                    DesignSceneSupport.splitScreen(1360, 1f, loader, covers, comments = false)
                }
            } finally {
                runBlocking { delay(80) }
            }
        }
        val files = Files.list(out).use { stream -> stream.filter { it.toString().endsWith(".png") }.toList() }
        assertEquals(11, files.size, "Expected 11 showcase PNGs in $out, got ${files.map { it.fileName }}")
        for (file in files) {
            assert(Files.size(file) > 10_000) { "Screenshot too small or blank: $file" }
        }
    }

    @Composable
    private fun settingsAppearance(width: Int, prefs: AppPreferences) {
        if (width >= 600) {
            DesignSceneSupport.shell(width, 1f, TopDestination.PROFILE, true) {
                SettingsScreen(
                    state = SettingsUiState(preferences = prefs, selectedSection = SettingsSection.APPEARANCE),
                    windowLayout = DesignSceneSupport.wide(width),
                    snackbarHostState = remember { SnackbarHostState() },
                    onAction = {},
                    availableStorageBytes = 42_600_000_000L,
                )
            }
        } else {
            DesignSceneSupport.shell(width, 1f, TopDestination.PROFILE, false) {
                SettingsScreen(
                    state = SettingsUiState(
                        preferences = prefs,
                        selectedSection = SettingsSection.APPEARANCE,
                        showingDetailOnCompact = true,
                    ),
                    windowLayout = DesignSceneSupport.compact(width),
                    snackbarHostState = remember { SnackbarHostState() },
                    onAction = {},
                    availableStorageBytes = 42_600_000_000L,
                )
            }
        }
    }

    @Composable
    private fun phoneShell(content: @Composable () -> Unit) {
        AdaptiveNavShell(
            layout = DesignSceneSupport.compact(400),
            currentDestination = TopDestination.FEED,
            showPrimaryNavigation = true,
            floatingNavBar = false,
            downloadBadgeCount = 2,
            onSelectDestination = {},
        ) { _ ->
            Box(Modifier.fillMaxSize()) { content() }
        }
    }

    @Composable
    private fun readerPhone(loader: ArticleImageLoader, covers: List<String>) {
        DetailScreen(
            listState = rememberLazyListState(),
            state = DesignFixtureData.detailUiState(covers, commentsOpen = false, withVideo = false),
            windowLayout = DesignSceneSupport.compact(400),
            imageLoader = loader,
            snackbarHostState = remember { SnackbarHostState() },
            selectVideoUrl = { "" },
            onAction = {},
        )
    }

    private fun shot(
        path: Path,
        width: Int,
        height: Int,
        accent: ThemeAccent,
        style: PaletteStyle,
        dark: Boolean = false,
        amoled: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        val mode = if (dark || amoled) ThemeMode.DARK else ThemeMode.LIGHT
        val scene = ImageComposeScene(width, height, coroutineContext = Dispatchers.Main) {
            AppTheme(
                themeMode = mode,
                amoledBlack = amoled,
                dynamicColor = false,
                accent = accent,
                paletteStyle = style,
                content = content,
            )
        }
        try {
            var nanos = 0L
            repeat(10) { frame ->
                nanos += 160_000_000L
                val image = scene.render(nanos)
                if (frame == 9) {
                    val data = image.encodeToData(EncodedImageFormat.PNG) ?: error("encode failed")
                    Files.write(path, data.bytes)
                }
                image.close()
                runBlocking { delay(45) }
            }
        } finally {
            scene.close()
        }
    }
}
