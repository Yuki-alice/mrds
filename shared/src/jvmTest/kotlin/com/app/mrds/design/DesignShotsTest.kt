package com.app.mrds.design

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.ContentScale
import coil3.PlatformContext
import coil3.compose.AsyncImage
import com.app.mrds.core.model.ArchiveAssetKind
import com.app.mrds.core.model.DownloadedMediaItem
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.AppPreferences
import com.app.mrds.core.model.Category
import com.app.mrds.core.model.CommentList
import com.app.mrds.core.model.FeedCardMode
import com.app.mrds.core.model.LibraryPost
import com.app.mrds.core.model.OfflineArchive
import com.app.mrds.core.model.PostBlock
import com.app.mrds.core.model.PostComment
import com.app.mrds.core.model.PostDetail
import com.app.mrds.core.model.PostSummary
import com.app.mrds.core.ui.adaptive.AdaptiveNavShell
import com.app.mrds.core.ui.adaptive.TopDestination
import com.app.mrds.core.ui.adaptive.WidthBucket
import com.app.mrds.core.ui.adaptive.WindowLayout
import com.app.mrds.core.ui.theme.AppTheme
import com.app.mrds.core.ui.component.media.GalleryImage
import com.app.mrds.core.ui.component.media.MediaGalleryViewer
import com.app.mrds.feature.detail.presentation.DetailScreen
import com.app.mrds.feature.detail.presentation.DetailUiState
import com.app.mrds.feature.download.presentation.DownloadScreen
import com.app.mrds.feature.download.presentation.DownloadUiState
import com.app.mrds.feature.feed.presentation.FeedScreen
import com.app.mrds.feature.feed.presentation.FeedUiState
import com.app.mrds.feature.feed.presentation.toFeedLayout
import com.app.mrds.feature.profile.presentation.model.ProfileShelf
import com.app.mrds.feature.profile.presentation.ProfileUiState
import com.app.mrds.feature.profile.presentation.ProfileScreen
import com.app.mrds.feature.search.presentation.SearchScreen
import com.app.mrds.feature.search.presentation.SearchUiState
import com.app.mrds.feature.settings.navigation.SettingsSection
import com.app.mrds.feature.settings.presentation.SettingsScreen
import com.app.mrds.feature.settings.presentation.SettingsUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.jetbrains.skia.EncodedImageFormat
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO
import kotlin.test.Test

/**
 * 设计对照截图工具：用真实 Compose 组件在 1360×888 / 400×872 逻辑尺寸下离屏渲染，
 * 输出到 build/design-shots/。只用于人工比对定稿，不参与产品逻辑。
 */
@OptIn(ExperimentalComposeUiApi::class)
class DesignShotsTest {

    @Test
    fun renderDesignShots(): Unit = runBlocking {
        // ImageComposeScene 的协程跑在 Dispatchers.Main（桌面即 AWT），测试体也必须在该线程上，
        // 否则场景关闭后残留的协程会和下一个测试的快照观察者抢线程。
        withContext(Dispatchers.Main) {
            val out = Path.of("build", "design-shots").toAbsolutePath()
            Files.createDirectories(out)
            val node = com.app.mrds.core.LocalNode()
            val covers = serveCovers(node)
            val loader = ArticleImageLoader(PlatformContext.INSTANCE, setOf(node.origin.toString()))
            try {
            // Warm the memory cache so AsyncImage paints on the first frames.
            covers.take(6).forEach { runCatching { loader.load(it, 512) } }

            shot(out.resolve("wide-feed-grid.png"), 1360, 888) {
                shell(1360) { FeedScreen(state = feedState(covers, FeedCardMode.LARGE), layout = wideLayout(1360, FeedCardMode.LARGE), selectedPostId = null, imageLoader = loader, snackbarHostState = remember { SnackbarHostState() }, onAction = {}) }
            }
            shot(out.resolve("phone-narrow-grid.png"), 320, 740) {
                shell(320) {
                    FeedScreen(
                        state = feedState(covers, FeedCardMode.LARGE),
                        layout = compactLayout(320, FeedCardMode.LARGE),
                        selectedPostId = null,
                        imageLoader = loader,
                        snackbarHostState = remember { SnackbarHostState() },
                        onAction = {},
                    )
                }
            }
            shot(out.resolve("wide-feed-list.png"), 1360, 888) {
                shell(1360) { FeedScreen(state = feedState(covers, FeedCardMode.COMPACT), layout = wideLayout(1360, FeedCardMode.COMPACT), selectedPostId = null, imageLoader = loader, snackbarHostState = remember { SnackbarHostState() }, onAction = {}) }
            }
            shot(out.resolve("wide-split-read.png"), 1360, 888) {
                split(1360, loader, covers, comments = false)
            }
            shot(out.resolve("wide-split-list.png"), 1360, 888) {
                split(1360, loader, covers, comments = false, cardMode = FeedCardMode.COMPACT)
            }
            shot(out.resolve("wide-split-comments.png"), 1360, 888) {
                split(1360, loader, covers, comments = true)
            }
            shot(out.resolve("wide-read-toolbar.png"), 1360, 888) {
                shell(1360) { DetailScreen(listState = rememberLazyListState(), state = detailState(covers, commentsOpen = false, withVideo = false), windowLayout = wide(1360), imageLoader = loader, snackbarHostState = remember { SnackbarHostState() }, selectVideoUrl = { "" }, onAction = {}) }
            }
            shot(out.resolve("wide-feed-night.png"), 1360, 888, dark = true) {
                shell(1360) { FeedScreen(state = feedState(covers, FeedCardMode.LARGE), layout = wideLayout(1360, FeedCardMode.LARGE), selectedPostId = null, imageLoader = loader, snackbarHostState = remember { SnackbarHostState() }, onAction = {}) }
            }
            shot(out.resolve("wide-read-full.png"), 1360, 888) {
                shell(1360) { DetailScreen(listState = rememberLazyListState(), state = detailState(covers, commentsOpen = false), windowLayout = wide(1360), imageLoader = loader, snackbarHostState = remember { SnackbarHostState() }, selectVideoUrl = { "" }, onAction = {}) }
            }
            shot(out.resolve("wide-download.png"), 1360, 888) {
                shell(1360, TopDestination.DOWNLOAD) { downloadPreview(loader, covers) }
            }
            shot(out.resolve("wide-profile.png"), 1360, 888) {
                shell(1360, TopDestination.PROFILE) { ProfileScreen(state = profileState(covers), downloadCount = 4, imageLoader = loader, onAction = {}, isDarkTheme = false) }
            }
            shot(out.resolve("wide-settings.png"), 1360, 888) {
                shell(1360, TopDestination.PROFILE) { SettingsScreen(state = SettingsUiState(selectedSection = SettingsSection.APPEARANCE), windowLayout = wide(1360), snackbarHostState = remember { SnackbarHostState() }, onAction = {}, availableStorageBytes = 42_600_000_000L) }
            }
            shot(out.resolve("phone-feed-grid.png"), 400, 872) {
                shell(400) { FeedScreen(state = feedState(covers, FeedCardMode.LARGE), layout = compactLayout(400, FeedCardMode.LARGE), selectedPostId = null, imageLoader = loader, snackbarHostState = remember { SnackbarHostState() }, onAction = {}) }
            }
            shot(out.resolve("phone-feed-list.png"), 400, 872) {
                shell(400) { FeedScreen(state = feedState(covers, FeedCardMode.COMPACT), layout = compactLayout(400, FeedCardMode.COMPACT), selectedPostId = null, imageLoader = loader, snackbarHostState = remember { SnackbarHostState() }, onAction = {}) }
            }
            shot(out.resolve("phone-read.png"), 400, 872) {
                Box(Modifier.fillMaxSize()) {
                    DetailScreen(listState = rememberLazyListState(), state = detailState(covers, commentsOpen = false), windowLayout = compact(400), imageLoader = loader, snackbarHostState = remember { SnackbarHostState() }, selectVideoUrl = { "" }, onAction = {})
                }
            }
            shot(out.resolve("phone-download.png"), 400, 872) {
                shell(400, TopDestination.DOWNLOAD) { downloadPreview(loader, covers) }
            }
            shot(out.resolve("phone-profile.png"), 400, 872) {
                shell(400, TopDestination.PROFILE) { ProfileScreen(state = profileState(covers), downloadCount = 4, imageLoader = loader, onAction = {}, isDarkTheme = false) }
            }
            shot(out.resolve("phone-settings.png"), 400, 872) {
                shell(400, TopDestination.PROFILE, primary = false) { SettingsScreen(state = SettingsUiState(selectedSection = SettingsSection.APPEARANCE), windowLayout = compact(400), snackbarHostState = remember { SnackbarHostState() }, onAction = {}, availableStorageBytes = 42_600_000_000L) }
            }
            shot(out.resolve("wide-search.png"), 1360, 888) {
                shell(1360) {
                    SearchScreen(
                        state = searchState(covers),
                        windowLayout = wide(1360),
                        imageLoader = loader,
                        snackbarHostState = remember { SnackbarHostState() },
                        onAction = {},
                    )
                }
            }
            shot(out.resolve("phone-search.png"), 400, 872) {
                shell(400, primary = false) {
                    SearchScreen(
                        state = searchState(covers),
                        windowLayout = compact(400),
                        imageLoader = loader,
                        snackbarHostState = remember { SnackbarHostState() },
                        onAction = {},
                    )
                }
            }
            shot(out.resolve("wide-focus.png"), 1360, 888) {
                // 专注阅读隐藏导航与列表：AppNavigation 在这里会把 showPrimaryNavigation 关掉。
                AdaptiveNavShell(
                    layout = wide(1360),
                    currentDestination = TopDestination.FEED,
                    showPrimaryNavigation = false,
                    floatingNavBar = false,
                    downloadBadgeCount = 0,
                    onSelectDestination = {},
                ) {
                    DetailScreen(
                        listState = rememberLazyListState(),
                        state = detailState(covers, commentsOpen = false, withVideo = false).copy(isImmersiveFullscreen = true),
                        windowLayout = wide(1360),
                        imageLoader = loader,
                        snackbarHostState = remember { SnackbarHostState() },
                        selectVideoUrl = { "" },
                        onAction = {},
                    )
                }
            }
            shot(out.resolve("wide-settings-reading.png"), 1360, 888) {
                shell(1360, TopDestination.PROFILE) {
                    SettingsScreen(
                        state = SettingsUiState(selectedSection = SettingsSection.READING),
                        windowLayout = wide(1360),
                        snackbarHostState = remember { SnackbarHostState() },
                        onAction = {},
                        availableStorageBytes = 42_600_000_000L,
                    )
                }
            }
            // Medium 档（700dp）：左侧导航轨 + 单列列表 / 整页详情，验证中间宽度不塌。
            shot(out.resolve("medium-feed-700.png"), 700, 800) {
                shell(700) {
                    FeedScreen(
                        state = feedState(covers, FeedCardMode.COMPACT),
                        layout = wide(700).toFeedLayout(FeedCardMode.COMPACT, hasSideDetailOpen = false),
                        selectedPostId = null,
                        imageLoader = loader,
                        snackbarHostState = remember { SnackbarHostState() },
                        onAction = {},
                    )
                }
            }
            shot(out.resolve("medium-read-700.png"), 700, 800) {
                shell(700) {
                    DetailScreen(
                        listState = rememberLazyListState(),
                        state = detailState(covers, commentsOpen = false, withVideo = false),
                        windowLayout = wide(700),
                        imageLoader = loader,
                        snackbarHostState = remember { SnackbarHostState() },
                        selectVideoUrl = { "" },
                        onAction = {},
                    )
                }
            }
            shot(out.resolve("wide-gallery.png"), 1360, 888) {
                MediaGalleryViewer(
                    images = covers.mapIndexed { index, url ->
                        GalleryImage.Remote(url, "示例图片 ${index + 1}")
                    },
                    initialIndex = 0,
                    imageLoader = loader,
                    onClose = {},
                    onDownload = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
            shot(out.resolve("phone-gallery.png"), 400, 872) {
                MediaGalleryViewer(
                    images = covers.mapIndexed { index, url ->
                        GalleryImage.Remote(url, "示例图片 ${index + 1}")
                    },
                    initialIndex = 0,
                    imageLoader = loader,
                    onClose = {},
                    onDownload = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
            } finally {
                loader.close()
                node.close()
                delay(200)
            }
            println("design shots -> $out")
        }
    }

    /**
     * 连续缩放验证：同一套组件在 360→1440 的连续宽度上都不崩，并记录断点处的分栏形态。
     * 只做渲染断言（不写全部截图），用于守住“不整体缩放、不按设备名分支”的要求。
     */
    @Test
    fun renderAcrossContinuousWidths(): Unit = runBlocking {
        withContext(Dispatchers.Main) {
            val node = com.app.mrds.core.LocalNode()
            val covers = serveCovers(node)
            val loader = ArticleImageLoader(PlatformContext.INSTANCE, setOf(node.origin.toString()))
            try {
            covers.take(4).forEach { runCatching { loader.load(it, 384) } }
            val widths = listOf(360, 420, 520, 600, 700, 780, 840, 960, 1024, 1100, 1280, 1360, 1440)
            for (width in widths) {
                val layout = wide(width)
                // 首页两种视图在每种宽度都要能渲染。
                listOf(FeedCardMode.LARGE, FeedCardMode.COMPACT).forEach { mode ->
                    renderOnly(width, 800) {
                        shell(width) {
                            FeedScreen(
                                state = feedState(covers, mode),
                                layout = layout.toFeedLayout(mode, hasSideDetailOpen = false),
                                selectedPostId = null,
                                imageLoader = loader,
                                snackbarHostState = remember { SnackbarHostState() },
                                onAction = {},
                            )
                        }
                    }
                }
                renderOnly(width, 800) {
                    Box(Modifier.fillMaxSize()) {
                        DetailScreen(
                            listState = rememberLazyListState(),
                            state = detailState(covers, commentsOpen = false, withVideo = false),
                            windowLayout = layout,
                            imageLoader = loader,
                            snackbarHostState = remember { SnackbarHostState() },
                            selectVideoUrl = { "" },
                            onAction = {},
                        )
                    }
                }
            }
            // 分栏阈值按“扣掉 82dp 导航轨后的真实宽度”推导：
            // <856 整页详情（840 宽只有 758 可用），856–1064 为 374 单列，>=1065 为 584 双列。
            check(wide(900).detailSplit == com.app.mrds.core.ui.adaptive.DetailSplitMode.NONE) {
                "900dp 应整页详情，实际 ${wide(900).detailSplit}"
            }
            check(wide(1100).detailSplit == com.app.mrds.core.ui.adaptive.DetailSplitMode.COLUMN) {
                "1100dp 应 374 单列分栏，实际 ${wide(1100).detailSplit}"
            }
            check(wide(1360).detailSplit == com.app.mrds.core.ui.adaptive.DetailSplitMode.DUO) {
                "1360dp 应 584 双列分栏，实际 ${wide(1360).detailSplit}"
            }
            check(wide(1360).splitFor(FeedCardMode.LARGE).paneWidthDp == 584)
            check(wide(1360).splitFor(FeedCardMode.COMPACT).paneWidthDp == 374)
            check(wide(1100).splitFor(FeedCardMode.LARGE).paneWidthDp == 374)
            check(compact(320).toFeedLayout(FeedCardMode.LARGE).columns == 1)
            check(compact(400).copy(fontScale = 1.3f).toFeedLayout(FeedCardMode.LARGE).columns == 1)
            check(compact(400).toFeedLayout(FeedCardMode.LARGE).columns == 2)
            check(wide(1360).feedGridColumns == 4 && wide(1000).feedGridColumns == 3)
            } finally {
                loader.close()
                node.close()
                delay(200)
            }
        }
    }

    private fun renderOnly(width: Int, height: Int, content: @Composable () -> Unit) {
        val scene = ImageComposeScene(width, height, coroutineContext = Dispatchers.Main) {
            AppTheme(themeMode = com.app.mrds.core.model.ThemeMode.LIGHT, dynamicColor = false) { content() }
        }
        try {
            var nanos = 0L
            repeat(3) {
                nanos += 200_000_000L
                scene.render(nanos).close()
                runBlocking { delay(40) }
            }
        } finally {
            scene.close()
            runBlocking { delay(80) }
        }
    }

    // ---- scene helpers -------------------------------------------------------

    private fun shot(path: Path, width: Int, height: Int, dark: Boolean = false, content: @Composable () -> Unit) {
        val mode = if (dark) com.app.mrds.core.model.ThemeMode.DARK else com.app.mrds.core.model.ThemeMode.LIGHT
        val scene = ImageComposeScene(width, height, coroutineContext = Dispatchers.Main) { AppTheme(themeMode = mode, dynamicColor = false) { content() } }
        try {
            var nanos = 0L
            repeat(8) {
                nanos += 160_000_000L
                val image = scene.render(nanos)
                if (it == 7) {
                    val data = image.encodeToData(EncodedImageFormat.PNG) ?: error("encode failed")
                    Files.write(path, data.bytes)
                }
                image.close()
                runBlocking { delay(60) }
            }
        } finally {
            scene.close()
        }
    }

    private fun wide(width: Int) = WindowLayout(
        widthBucket = when {
            width >= 1280 -> WidthBucket.LARGE
            width >= 840 -> WidthBucket.EXPANDED
            width >= 600 -> WidthBucket.MEDIUM
            else -> WidthBucket.COMPACT
        },
        widthDp = width,
    )

    private fun compact(width: Int) = WindowLayout(WidthBucket.COMPACT, width)

    private fun wideLayout(width: Int, mode: FeedCardMode) = wide(width).toFeedLayout(mode, hasSideDetailOpen = false)

    private fun compactLayout(width: Int, mode: FeedCardMode) = compact(width).toFeedLayout(mode, hasSideDetailOpen = false)

    @Composable
    private fun shell(
        width: Int,
        destination: TopDestination = TopDestination.FEED,
        primary: Boolean = true,
        content: @Composable () -> Unit,
    ) {
        AdaptiveNavShell(
            layout = wide(width),
            currentDestination = destination,
            showPrimaryNavigation = primary,
            floatingNavBar = false,
            downloadBadgeCount = 2,
            onSelectDestination = {},
        ) {
            Box(Modifier.fillMaxSize()) { content() }
        }
    }

    /**
     * 分栏阅读：584dp 左栏（双列网格）+ 1dp 分隔线 + 正文，与 FeedDetailStrategy 一致。
     * 打开评论时 AppNavigation 会收起左栏（正文独占 + 438dp 讨论栏），这里按同样形态渲染。
     */
    @Composable
    private fun split(width: Int, loader: ArticleImageLoader, covers: List<String>, comments: Boolean, cardMode: FeedCardMode = FeedCardMode.LARGE) {
        val layout = wide(width)
        AdaptiveNavShell(
            layout = layout,
            currentDestination = TopDestination.FEED,
            showPrimaryNavigation = true,
            floatingNavBar = false,
            downloadBadgeCount = 2,
            onSelectDestination = {},
        ) {
            if (comments) {
                Box(Modifier.fillMaxSize()) {
                    DetailScreen(
                        listState = rememberLazyListState(),
                        state = detailState(covers, commentsOpen = true),
                        windowLayout = layout,
                        imageLoader = loader,
                        snackbarHostState = remember { SnackbarHostState() },
                        selectVideoUrl = { "" },
                        onAction = {},
                    )
                }
            } else {
                Row(Modifier.fillMaxSize()) {
                    Box(Modifier.width(layout.splitFor(cardMode).paneWidthDp.dp).fillMaxHeight()) {
                        FeedScreen(
                            state = feedState(covers, cardMode),
                            layout = layout.toFeedLayout(cardMode, hasSideDetailOpen = true),
                            selectedPostId = "p0",
                            imageLoader = loader,
                            snackbarHostState = remember { SnackbarHostState() },
                            onAction = {},
                        )
                    }
                    Box(Modifier.width(1.dp).fillMaxHeight()) {
                        Box(Modifier.fillMaxSize())
                    }
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        DetailScreen(
                            listState = rememberLazyListState(),
                            state = detailState(covers, commentsOpen = false),
                            windowLayout = layout,
                            imageLoader = loader,
                            snackbarHostState = remember { SnackbarHostState() },
                            selectVideoUrl = { "" },
                            onAction = {},
                        )
                    }
                }
            }
        }
    }

    // ---- fixtures ------------------------------------------------------------

    private fun serveCovers(node: com.app.mrds.core.LocalNode): List<String> {
        // Optional local fixture photos in article order. No external requests.
        val photos = (0..9).map { Path.of("build", "design-shots", "input", "$it.jpg") }
        if (photos.all { Files.isRegularFile(it) }) {
            return photos.mapIndexed { index, file ->
                node.content["/cover-$index.jpg"] = Files.readAllBytes(file)
                "${node.origin}/cover-$index.jpg"
            }
        }
        val palettes = listOf(
            Triple(Color(0x2E7F8E), Color(0xBEE6EC), Color(0x123B44)),
            Triple(Color(0x8E5B3A), Color(0xF3D6B8), Color(0x3A2316)),
            Triple(Color(0x2F6B4F), Color(0xD6EFD9), Color(0x14301F)),
            Triple(Color(0x4A5C8E), Color(0xCFD9F5), Color(0x1B2440)),
            Triple(Color(0x8E5C6B), Color(0xF5D2DC), Color(0x3A1A24)),
            Triple(Color(0x6B6B45), Color(0xEDEFC7), Color(0x2C2C18)),
        )
        return palettes.mapIndexed { index, (a, b, c) ->
            val image = BufferedImage(960, 540, BufferedImage.TYPE_INT_RGB)
            val g = image.createGraphics()
            for (y in 0 until 540) {
                val t = y / 539f
                val mixed = java.awt.Color(
                    (a.red + (b.red - a.red) * t).toInt(),
                    (a.green + (b.green - a.green) * t).toInt(),
                    (a.blue + (b.blue - a.blue) * t).toInt(),
                )
                g.color = mixed
                g.drawLine(0, y, 960, y)
            }
            g.color = c
            g.fillOval(120 + index * 40, 300 - index * 20, 320, 220)
            g.color = b
            g.fillRect(0, 430, 960, 110)
            g.dispose()
            val bytes = ByteArrayOutputStream().use { ImageIO.write(image, "png", it); it.toByteArray() }
            node.content["/cover-$index.png"] = bytes
            "${node.origin}/cover-$index.png"
        }
    }

    private fun categories() = listOf("全部", "旅行", "摄影", "影像", "生活", "人文")

    private fun feedState(covers: List<String>, mode: FeedCardMode): FeedUiState = FeedUiState(
        items = titles.mapIndexed { index, title ->
            PostSummary(
                id = "p$index",
                url = "/archives/$index/",
                title = title,
                author = authors[index % authors.size],
                publishedAt = null,
                publishedLabel = labels[index % labels.size],
                categories = listOf(categories()[1 + index % 5]),
                coverUrl = covers[index % covers.size],
                hot = index % 5 < 3,
            )
        },
        categories = categories().drop(1).map { Category(it, it) },
        selectedCategorySlug = null,
        cardMode = mode,
        isInitialLoading = false,
        hasNextPage = true,
    )

    private fun detailState(covers: List<String>, commentsOpen: Boolean, withVideo: Boolean = true): DetailUiState {
        val blocks = buildList<PostBlock> {
            add(PostBlock.Text("b1", "从镰仓到藤泽，十公里的铁轨有一半藏在小巷里。拐过腰越的路口，海就到了眼前。", "p"))
            add(PostBlock.Image("m1", "img-1", covers.last(), "镰仓高校前，等一列电车经过。"))
            add(PostBlock.Text("b2", "道口的铃响了，站台上只剩我一个人。隔着公路，海浪声和电车声交叠在一起。等最后一节车厢驶过，路对面的海面重新连成一片。", "p"))
            if (withVideo) add(PostBlock.Video("v1", "video-1", sources = emptyList()))
            add(PostBlock.Text("b3", "沿着海岸线再往西，路灯还没有亮。沙滩上留下两行脚印，很快被潮水抹平。", "p"))
            add(PostBlock.Image("m2", "img-2", covers[2], "傍晚的江之电，车厢里亮起灯。"))
            add(PostBlock.Text("b4", "回程的车厢里有人抱着冲浪板睡着，广播报站的声音被海风盖过去一半。", "p"))
        }
        val detail = PostDetail(
            id = "8316",
            title = "沿着海岸线，坐一趟江之电",
            author = "林屿",
            authorId = "12",
            publishedAt = null,
            publishedLabel = "12 分钟前",
            categories = listOf(Category("travel", "旅行")),
            tags = listOf(
                com.app.mrds.core.model.PostLink("江之电", "https://example.com/tag/enoden/"),
                com.app.mrds.core.model.PostLink("镰仓散步", "https://example.com/tag/kamakura/"),
            ),
            blocks = blocks,
            filteredNodes = 0,
        )
        return DetailUiState(
            postId = "8316",
            initialTitle = detail.title,
            initialCoverUrl = covers[0],
            detail = detail,
            isLoading = false,
            isFavorite = true,
            comments = CommentList(
                count = 128,
                topLevel = 24,
                items = listOf(
                    PostComment("c1", "", "去年也坐过这一段，刚出小巷，车厢里的人都转头看海了。", null, "9 分钟前", "周日来信", null, false, false, false, true, emptyList()),
                    PostComment("c2", "", "想知道第一段视频是几点拍的？光照到车窗上的颜色好漂亮。", null, "8 分钟前", "木木", null, false, false, true, false, listOf(
                        PostComment("c2-1", "c2", "我是上个月去的，下午四点左右光线最好。", null, "7 分钟前", "旅人甲", null, false, false, false, false, emptyList()),
                        PostComment("c2-2", "c2", "同感觉，靠右窗位置更出片。", null, "6 分钟前", "旅人乙", null, false, false, false, false, emptyList()),
                    )),
                    PostComment("c3", "", "喜欢道口那张照片，连等车的时间都变慢了。", null, "6 分钟前", "远山", null, false, false, false, false, emptyList()),
                    PostComment("c4", "", "第二段里浪打过来的声音，戴上耳机听特别清楚。", null, "4 分钟前", "阿澈", null, false, false, false, false, emptyList()),
                ),
            ),
            commentsOpen = commentsOpen,
            bodyTextSizeSp = 17,
            maxLineWidthDp = 680,
        )
    }

    @Composable
    private fun downloadPreview(loader: ArticleImageLoader, covers: List<String>) {
        val images = archives.mapIndexed { i, post ->
            DownloadedMediaItem(
                postId = post.postId,
                postTitle = post.title,
                mediaId = "cover-$i",
                kind = ArchiveAssetKind.IMAGE,
                relativePath = "art/$i.jpg",
                manifestPath = null,
                bytes = 1024,
                archivedAt = post.archivedAt,
                belongsToFullPost = post.isFullPost,
            )
        }
        DownloadScreen(
            state = DownloadUiState(
                archives = archives,
                images = images,
                videos = listOf(images.first().copy(mediaId = "clip", kind = ArchiveAssetKind.VIDEO_MP4)),
                downloadedCount = archives.size,
                totalDownloadedBytes = archives.sumOf { it.totalBytes },
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onAction = {},
            availableBytes = 42_600_000_000L,
            thumbnail = { path ->
                val index = images.indexOfFirst { it.relativePath == path }
                val cover = covers[listOf(2, 1, 7, 4)[index] % covers.size]
                AsyncImage(
                    model = remember(cover) { loader.request(cover, previewSize = 512) },
                    imageLoader = loader.coil,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            },
        )
    }

    private fun profileState(covers: List<String>): ProfileUiState = ProfileUiState(
        favorites = library.take(3),
        watchLater = library.take(3),
        history = library.mapIndexed { i, p -> p.copy(coverUrl = covers[i % covers.size]) },
        selectedShelf = ProfileShelf.HISTORY,
    )

    private fun searchState(covers: List<String>): SearchUiState = SearchUiState(
        query = "海岸线",
        categories = categories().drop(1).map { Category(it, it) },
        recentSearches = listOf("海岸线", "京都", "长图", "冲浪"),
        results = feedState(covers, FeedCardMode.COMPACT).items,
        isLoading = false,
        hasSearched = true,
        hasNextPage = true,
    )

    private val titles = listOf(
        "沿着海岸线，坐一趟江之电：从镰仓到藤泽的十公里慢行记",
        "华灯初上，再走一遍京都二年坂：石板路上的倒影比天空先变成蓝色",
        "浪头落下之前，摄影师在看什么？防水相机里的一次冲浪跟拍",
        "藏在山谷里的木屋，一年只开四个月，主人留给我们一把钥匙",
        "雨天的城市，有另一种颜色：写字楼玻璃上流动的霓虹与车灯",
        "荒漠上的公路，通往日落的方向，没有路灯的夜空交给了星星",
        "旧书店里的周日下午，纸页的味道比咖啡更容易让人停下来",
        "听见森林醒来的声音：一支麦克风在树冠层守了整整一夜",
        "雪线之上，风从哪里来：跟随巡山员走完最后一段林线",
        "在七里滨下车，等一盏灯亮起：海边小镇的傍晚与末班车",
    )

    private val authors = listOf("林屿", "陈小满", "岸线工作室", "山野来信", "周昀", "张北", "慢读编辑部", "野外录音室", "阿岳", "川川")
    private val labels = listOf("12 分钟前", "28 分钟前", "46 分钟前", "1 小时前", "2 小时前", "3 小时前", "4 小时前", "5 小时前", "6 小时前", "昨天")

    private val now = kotlin.time.Clock.System.now().epochSeconds
    private val archives = listOf(
        Triple("浪头落下之前，摄影师在看什么？", 186L, "今天"),
        Triple("华灯初上，再走一遍京都二年坂", 23L, "昨天"),
        Triple("听见森林醒来的声音", 92L, "昨天"),
        Triple("雨天的城市，有另一种颜色", 16L, "昨天"),
    ).mapIndexed { index, (title, mb, day) ->
        OfflineArchive(
            postId = "a$index",
            schemaVersion = 1,
            manifestPath = "a$index/post.json",
            integrity = com.app.mrds.core.model.ArchiveIntegrity.COMPLETE,
            totalBytes = mb * 1024 * 1024,
            imageCount = if (index == 0) 9 else 1,
            videoCount = if (index == 0) 2 else 0,
            isFullPost = index == 0,
            title = title,
            author = authors[index % authors.size],
            tags = emptyList(),
            bodyText = "摄影师阿澈带着一台防水相机游进浪区，等一个只有半秒钟的瞬间。",
            archivedAt = kotlin.time.Instant.fromEpochSeconds(now - index * 86_400L),
            updatedAt = kotlin.time.Instant.fromEpochSeconds(now - index * 86_400L),
        )
    }

    private val library = titles.take(7).mapIndexed { index, title ->
        LibraryPost(
            postId = "l$index",
            title = title,
            author = authors[index % authors.size],
            coverUrl = null,
            categories = listOf(categories()[1 + index % 5]),
            favoriteAt = kotlin.time.Instant.fromEpochSeconds(now),
            watchLaterAt = null,
            lastOpenedAt = kotlin.time.Instant.fromEpochSeconds(now - index * 3600L),
            updatedAt = kotlin.time.Instant.fromEpochSeconds(now - index * 3600L),
        )
    }
}
