package com.app.mrds.design

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import coil3.PlatformContext
import com.app.mrds.core.LocalNode
import com.app.mrds.core.SemanticsQuery
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.FeedCardMode
import com.app.mrds.core.model.ThemeMode
import com.app.mrds.core.ui.adaptive.AdaptiveNavShell
import com.app.mrds.core.ui.adaptive.DetailSplitMode
import com.app.mrds.core.ui.adaptive.TopDestination
import com.app.mrds.core.ui.component.PostListRow
import com.app.mrds.core.ui.component.PostRowStyle
import com.app.mrds.core.ui.component.PostTileStyle
import com.app.mrds.core.ui.component.spec
import com.app.mrds.core.ui.theme.AppTheme
import com.app.mrds.core.ui.component.media.GalleryImage
import com.app.mrds.core.ui.component.media.MediaGalleryViewer
import com.app.mrds.feature.detail.presentation.DetailScreen
import com.app.mrds.feature.download.presentation.DownloadScreen
import com.app.mrds.feature.feed.presentation.FeedScreen
import com.app.mrds.feature.feed.presentation.toFeedLayout
import com.app.mrds.feature.profile.presentation.ProfileScreen
import com.app.mrds.feature.search.presentation.SearchScreen
import com.app.mrds.feature.settings.navigation.SettingsSection
import com.app.mrds.feature.settings.presentation.SettingsScreen
import com.app.mrds.feature.settings.presentation.SettingsUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.jetbrains.skia.EncodedImageFormat
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * 设计对照截图工具：用真实 Compose 组件在 1360×888 / 400×872 逻辑尺寸下离屏渲染，
 * 输出到 build/design-shots/。封面默认使用 100% 合成的多层风景画（可用 input/0.jpg–9.jpg 覆盖）。
 */
@OptIn(ExperimentalComposeUiApi::class)
class DesignShotsTest {

    @Test
    fun feedCollapsesAndRevealsAboveFloatingNavigation(): Unit = runBlocking {
        withContext(Dispatchers.Main) {
            val out = Files.createDirectories(Path.of("build", "design-shots"))
            val node = LocalNode()
            val covers = DesignSceneSupport.serveCovers(node)
            val loader = ArticleImageLoader(PlatformContext.INSTANCE, setOf(node.origin.toString()))
            val floating = mutableStateOf(true)
            val destination = mutableStateOf(TopDestination.FEED)
            val feed = mutableStateOf(DesignFixtureData.feedUiState(covers, FeedCardMode.COMPACT))
            val scene = ImageComposeScene(400, 872, coroutineContext = Dispatchers.Main) {
                AppTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                    AdaptiveNavShell(compact(400), destination.value, true, floating.value, 2, { destination.value = it }) { padding ->
                        Column(Modifier.fillMaxSize().padding(padding)) {
                            FeedScreen(
                                state = feed.value,
                                layout = compact(400).toFeedLayout(feed.value.cardMode),
                                selectedPostId = null,
                                imageLoader = loader,
                                snackbarHostState = remember { SnackbarHostState() },
                                onAction = {},
                            )
                        }
                    }
                }
            }
            try {
                covers.forEach { loader.load(it, 384) }
                var ms = 0L
                suspend fun frame() {
                    ms += 32
                    scene.render(ms * 1_000_000).close()
                    delay(8)
                }
                suspend fun swipe(from: Float, to: Float) {
                    fun event(type: PointerEventType, y: Float) {
                        scene.sendPointerEvent(type, Offset(160f, y), timeMillis = ms, type = PointerType.Touch)
                    }
                    event(PointerEventType.Press, from)
                    repeat(10) {
                        frame()
                        event(PointerEventType.Move, from + (to - from) * (it + 1) / 10)
                    }
                    repeat(5) { frame() }
                    event(PointerEventType.Release, to)
                    repeat(20) { frame() }
                }
                fun capture(name: String) {
                    val image = scene.render(ms * 1_000_000)
                    try {
                        val data = checkNotNull(image.encodeToData(EncodedImageFormat.PNG))
                        Files.write(out.resolve("phone-feed-$name.png"), data.bytes)
                    } finally {
                        image.close()
                    }
                }
                fun bounds(text: String) = assertNotNull(
                    SemanticsQuery.findByText(scene.semanticsOwners.first().rootSemanticsNode, text), text,
                ).boundsInRoot
                repeat(30) { frame() }
                capture("floating")
                fun clickHome() {
                    val home = assertNotNull(SemanticsQuery.findByText(scene.semanticsOwners.first().rootSemanticsNode, "首页"))
                    assertTrue(SemanticsQuery.click(home))
                }
                val initial = bounds("全部").top
                // 可点击卡片合并了子节点语义，检查标题位置时读取原始 Text 节点。
                fun titleBounds(index: Int) = assertNotNull(
                    SemanticsQuery.findByText(scene.semanticsOwners.first().unmergedRootSemanticsNode, DesignFixtureData.titles[index]),
                ).boundsInRoot
                assertTrue(titleBounds(0).left in 160f..190f, "列表标题应在左侧宽幅封面之后 ${titleBounds(0)}")
                val light = ImageIO.read(out.resolve("phone-feed-floating.png").toFile())
                for (y in listOf(32, 90, 150)) {
                    assertEquals(java.awt.Color.WHITE.rgb, light.getRGB(2, y), "浅色首页应使用白色背景")
                }
                val visibleBottom = DesignFixtureData.titles.mapNotNull {
                    SemanticsQuery.findByText(scene.semanticsOwners.first().rootSemanticsNode, it)?.boundsInRoot?.bottom
                }.max()
                assertTrue(visibleBottom > 872f - 84f, "列表应延伸到浮动栏下方")
                swipe(650f, 390f)
                capture("collapsed")
                assertTrue(bounds("全部").top < initial - 50f)
                swipe(360f, 480f)
                capture("revealed")
                assertTrue(bounds("全部").top >= initial - 1f)
                repeat(2) { swipe(740f, 150f) }
                capture("end")
                val footer = bounds("加载更多")
                assertTrue(footer.height > 0 && footer.bottom <= 872f - 84f, "列表末尾被浮动栏遮挡 $footer")

                clickHome()
                repeat(60) { frame() }
                assertTrue(bounds(DesignFixtureData.titles[0]).top in 0f..200f)
                assertTrue(bounds("全部").top >= initial - 1f)

                val grid = DesignFixtureData.feedUiState(covers, FeedCardMode.LARGE)
                feed.value = grid.copy(
                    selectedCategorySlug = grid.categories.first().slug,
                    items = List(48) { index ->
                        grid.items[index % grid.items.size].let { post ->
                            post.copy(id = "grid-$index", title = if (index < grid.items.size) post.title else "$index · ${post.title}")
                        }
                    },
                )
                repeat(30) { frame() }
                val firstTitle = DesignFixtureData.titles[0]
                val firstTop = bounds(firstTitle).top
                assertTrue(titleBounds(0).left < 30f && titleBounds(1).left > 200f)
                assertTrue(firstTop == bounds(DesignFixtureData.titles[1]).top)
                for (useFloating in listOf(true, false)) {
                    floating.value = useFloating
                    repeat(15) { frame() }
                    repeat(3) { swipe(740f, 150f) }
                    swipe(280f, 430f)
                    val root = scene.semanticsOwners.first().rootSemanticsNode
                    assertTrue(SemanticsQuery.findByDesc(root, "回到顶部") == null)
                    val mode = if (useFloating) "floating" else "standard"
                    capture("grid-$mode-scrolled")
                    if (!useFloating) {
                        // 只切换底栏选中态，保持列表挂载，检测普通切回首页是否误发回顶事件。
                        destination.value = TopDestination.DOWNLOAD
                        repeat(20) { frame() }
                        clickHome()
                        repeat(60) { frame() }
                        assertTrue(SemanticsQuery.findByText(scene.semanticsOwners.first().rootSemanticsNode, firstTitle) == null)
                    }
                    clickHome()
                    repeat(60) { frame() }
                    assertTrue(bounds(firstTitle).top == firstTop)
                    assertTrue(bounds("全部").top >= initial - 1f)
                    capture("grid-$mode-top")
                }

                // 用确定尺寸的测试图验证真实解码后的排版，不依赖本机照片。
                fun cover(width: Int, height: Int): String {
                    val path = "/ratio-$width-$height.png"
                    val bytes = ByteArrayOutputStream()
                    ImageIO.write(BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "png", bytes)
                    node.content[path] = bytes.toByteArray()
                    return "${node.origin}$path"
                }
                val mixed = listOf(cover(600, 200), cover(200, 300)) + covers
                mixed.take(2).forEach { loader.load(it, 960) }
                feed.value = DesignFixtureData.feedUiState(mixed, FeedCardMode.LARGE)
                repeat(35) { frame() }
                // 178dp 列宽下，3:1 和 2:3 的封面分别约 59dp 和 267dp。
                assertTrue(titleBounds(1).top - titleBounds(0).top in 205f..211f)
                val nextCard = bounds(DesignFixtureData.titles[2])
                assertTrue(nextCard.left < 30f && nextCard.top < titleBounds(1).top, "短列应在相邻长图结束前接续下一张卡片")
                feed.value = DesignFixtureData.feedUiState(mixed, FeedCardMode.COMPACT)
                repeat(35) { frame() }
                assertTrue(titleBounds(0).left in 168f..172f)
                assertTrue(titleBounds(1).left in 90f..94f, "竖图要按最大高度收窄，保留原始比例")
            } finally {
                scene.close()
                loader.close()
                node.close()
            }
        }
    }

    @Test
    fun renderDesignShots(): Unit = runBlocking {
        // ImageComposeScene 的协程跑在 Dispatchers.Main（桌面即 AWT），测试体也必须在该线程上，
        // 否则场景关闭后残留的协程会和下一个测试的快照观察者抢线程。
        withContext(Dispatchers.Main) {
            val out = Path.of("build", "design-shots").toAbsolutePath()
            Files.createDirectories(out)
            val node = LocalNode()
            val covers = DesignSceneSupport.serveCovers(node)
            val loader = ArticleImageLoader(PlatformContext.INSTANCE, setOf(node.origin.toString()))
            try {
                // Warm the memory cache so AsyncImage paints on the first frames.
                covers.forEach { runCatching { loader.load(it, 960) } }

                shot(out.resolve("wide-feed-grid.png"), 1360, 888) {
                    shell(1360) { DesignSceneSupport.feedScreen(1360, 1f, FeedCardMode.LARGE, loader, covers) }
                }
                shot(out.resolve("phone-narrow-grid.png"), 320, 740) {
                    shell(320) { DesignSceneSupport.feedScreen(320, 1f, FeedCardMode.LARGE, loader, covers) }
                }
                shot(out.resolve("wide-feed-list.png"), 1360, 888) {
                    shell(1360) { DesignSceneSupport.feedScreen(1360, 1f, FeedCardMode.COMPACT, loader, covers) }
                }
                shot(out.resolve("wide-split-read.png"), 1360, 888) {
                    DesignSceneSupport.splitScreen(1360, 1f, loader, covers, comments = false)
                }
                shot(out.resolve("wide-split-list.png"), 1360, 888) {
                    DesignSceneSupport.splitScreen(1360, 1f, loader, covers, comments = false, cardMode = FeedCardMode.COMPACT)
                }
                shot(out.resolve("wide-split-comments.png"), 1360, 888) {
                    DesignSceneSupport.splitScreen(1360, 1f, loader, covers, comments = true)
                }
                shot(out.resolve("wide-read-toolbar.png"), 1360, 888) {
                    shell(1360) { detailScreen(1360, 1f, commentsOpen = false, withVideo = false, loader = loader, covers = covers) }
                }
                shot(out.resolve("wide-feed-night.png"), 1360, 888, dark = true) {
                    shell(1360) { DesignSceneSupport.feedScreen(1360, 1f, FeedCardMode.LARGE, loader, covers) }
                }
                shot(out.resolve("wide-read-full.png"), 1360, 888) {
                    shell(1360) { detailScreen(1360, 1f, commentsOpen = false, withVideo = true, loader = loader, covers = covers) }
                }
                shot(out.resolve("wide-download.png"), 1360, 888) {
                    shell(1360, destination = TopDestination.DOWNLOAD) { DesignSceneSupport.downloadScreen(loader, covers) }
                }
                shot(out.resolve("wide-profile.png"), 1360, 888) {
                    shell(1360, destination = TopDestination.PROFILE) { DesignSceneSupport.profileScreen(loader, covers) }
                }
                shot(out.resolve("wide-settings.png"), 1360, 888) {
                    shell(1360, destination = TopDestination.PROFILE) {
                        SettingsScreen(
                            state = SettingsUiState(selectedSection = SettingsSection.APPEARANCE),
                            windowLayout = DesignSceneSupport.wide(1360),
                            snackbarHostState = remember { SnackbarHostState() },
                            onAction = {},
                            availableStorageBytes = 42_600_000_000L,
                        )
                    }
                }
                shot(out.resolve("phone-feed-grid.png"), 400, 872) {
                    shell(400) { DesignSceneSupport.feedScreen(400, 1f, FeedCardMode.LARGE, loader, covers) }
                }
                shot(out.resolve("phone-feed-list.png"), 400, 872) {
                    shell(400) { DesignSceneSupport.feedScreen(400, 1f, FeedCardMode.COMPACT, loader, covers) }
                }
                shot(out.resolve("phone-read.png"), 400, 872) {
                    detailScreen(400, 1f, commentsOpen = false, withVideo = true, loader = loader, covers = covers)
                }
                shot(out.resolve("phone-download.png"), 400, 872) {
                    shell(400, destination = TopDestination.DOWNLOAD) { DesignSceneSupport.downloadScreen(loader, covers) }
                }
                shot(out.resolve("phone-profile.png"), 400, 872) {
                    shell(400, destination = TopDestination.PROFILE) { DesignSceneSupport.profileScreen(loader, covers) }
                }
                shot(out.resolve("phone-settings.png"), 400, 872) {
                    shell(400, destination = TopDestination.PROFILE, primary = false) {
                        SettingsScreen(
                            state = SettingsUiState(selectedSection = SettingsSection.APPEARANCE),
                            windowLayout = DesignSceneSupport.compact(400),
                            snackbarHostState = remember { SnackbarHostState() },
                            onAction = {},
                            availableStorageBytes = 42_600_000_000L,
                        )
                    }
                }
                shot(out.resolve("wide-search.png"), 1360, 888) {
                    shell(1360) { DesignSceneSupport.searchScreen(1360, 1f, loader, covers) }
                }
                shot(out.resolve("phone-search.png"), 400, 872) {
                    shell(400, primary = false) { DesignSceneSupport.searchScreen(400, 1f, loader, covers) }
                }
                shot(out.resolve("wide-focus.png"), 1360, 888) {
                    // 专注阅读隐藏导航与列表：AppNavigation 在这里会把 showPrimaryNavigation 关掉。
                    AdaptiveNavShell(
                        layout = DesignSceneSupport.wide(1360),
                        currentDestination = TopDestination.FEED,
                        showPrimaryNavigation = false,
                        floatingNavBar = false,
                        downloadBadgeCount = 0,
                        onSelectDestination = {},
                    ) { _ ->
                        DetailScreen(
                            listState = rememberLazyListState(),
                            state = DesignFixtureData.detailUiState(covers, commentsOpen = false, withVideo = false)
                                .copy(isImmersiveFullscreen = true),
                            windowLayout = DesignSceneSupport.wide(1360),
                            imageLoader = loader,
                            snackbarHostState = remember { SnackbarHostState() },
                            selectVideoUrl = { "" },
                            onAction = {},
                        )
                    }
                }
                shot(out.resolve("wide-settings-reading.png"), 1360, 888) {
                    shell(1360, destination = TopDestination.PROFILE) {
                        SettingsScreen(
                            state = SettingsUiState(selectedSection = SettingsSection.READING),
                            windowLayout = DesignSceneSupport.wide(1360),
                            snackbarHostState = remember { SnackbarHostState() },
                            onAction = {},
                            availableStorageBytes = 42_600_000_000L,
                        )
                    }
                }
                // Medium 档（700dp）：左侧导航轨 + 单列列表 / 整页详情，验证中间宽度不塌。
                shot(out.resolve("medium-feed-700.png"), 700, 800) {
                    shell(700) { DesignSceneSupport.feedScreen(700, 1f, FeedCardMode.COMPACT, loader, covers) }
                }
                shot(out.resolve("medium-read-700.png"), 700, 800) {
                    shell(700) { detailScreen(700, 1f, commentsOpen = false, withVideo = false, loader = loader, covers = covers) }
                }
                shot(out.resolve("wide-gallery.png"), 1360, 888) {
                    MediaGalleryViewer(
                        images = covers.mapIndexed { index, url ->
                            GalleryImage.Remote(url, "合成风景样片 ${index + 1}")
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
                            GalleryImage.Remote(url, "合成风景样片 ${index + 1}")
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
     * 连续缩放验证：同一套组件在 320→1360 的连续宽度上都不崩，并记录断点处的分栏形态。
     * 只做渲染断言（不写全部截图），用于守住“不整体缩放、不按设备名分支”的要求。
     */
    @Test
    fun renderAcrossContinuousWidths(): Unit = runBlocking {
        withContext(Dispatchers.Main) {
            val node = LocalNode()
            val covers = DesignSceneSupport.serveCovers(node)
            val loader = ArticleImageLoader(PlatformContext.INSTANCE, setOf(node.origin.toString()))
            try {
                covers.forEach { runCatching { loader.load(it, 960) } }
                val widths = listOf(320, 360, 420, 520, 600, 700, 780, 840, 900, 937, 938, 1024, 1100, 1147, 1280, 1360)
                for (width in widths) {
                    val layout = DesignSceneSupport.wide(width, fontScale = 1.3f)
                    // 首页两种视图在每种宽度都要能渲染（fontScale 1.3 压测长标题）。
                    listOf(FeedCardMode.LARGE, FeedCardMode.COMPACT).forEach { mode ->
                        renderOnly(width, 800, fontScale = 1.3f) {
                            shell(width, fontScale = 1.3f) {
                                FeedScreen(
                                    state = DesignFixtureData.feedUiState(covers, mode),
                                    layout = layout.toFeedLayout(mode, hasSideDetailOpen = false),
                                    selectedPostId = null,
                                    imageLoader = loader,
                                    snackbarHostState = remember { SnackbarHostState() },
                                    onAction = {},
                                )
                            }
                        }
                    }
                    renderOnly(width, 800, fontScale = 1.3f) {
                        shell(width, fontScale = 1.3f, primary = width >= 600) {
                            detailScreen(width, 1.3f, commentsOpen = false, withVideo = false, loader = loader, covers = covers)
                        }
                    }
                }
                // 分栏阈值按“扣掉 82dp 导航轨后的真实宽度”推导：
                // <856 整页详情，856–1064 为 374 单列，>=1065 为 584 双列。
                check(wide(900).detailSplit == DetailSplitMode.NONE) {
                    "900dp 应整页详情，实际 ${wide(900).detailSplit}"
                }
                check(wide(937).detailSplit == DetailSplitMode.NONE) {
                    "937dp（扣轨后 855）应整页详情，实际 ${wide(937).detailSplit}"
                }
                check(wide(938).detailSplit == DetailSplitMode.COLUMN) {
                    "938dp（扣轨后 856）应 374 单列分栏，实际 ${wide(938).detailSplit}"
                }
                check(wide(1100).detailSplit == DetailSplitMode.COLUMN) {
                    "1100dp 应 374 单列分栏，实际 ${wide(1100).detailSplit}"
                }
                check(wide(1146).detailSplit == DetailSplitMode.COLUMN) {
                    "1146dp（扣轨后 1064）应 COLUMN，实际 ${wide(1146).detailSplit}"
                }
                check(wide(1147).detailSplit == DetailSplitMode.DUO) {
                    "1147dp（扣轨后 1065）应 DUO，实际 ${wide(1147).detailSplit}"
                }
                check(wide(1360).detailSplit == DetailSplitMode.DUO) {
                    "1360dp 应 584 双列分栏，实际 ${wide(1360).detailSplit}"
                }
                check(wide(1360).splitFor(FeedCardMode.LARGE).paneWidthDp == 584)
                check(wide(1360).splitFor(FeedCardMode.COMPACT).paneWidthDp == 374)
                check(wide(1100).splitFor(FeedCardMode.LARGE).paneWidthDp == 374)
                check(compact(320).toFeedLayout(FeedCardMode.LARGE).columns == 1)
                check(compact(400, fontScale = 1.3f).toFeedLayout(FeedCardMode.LARGE).columns == 1)
                check(compact(400).toFeedLayout(FeedCardMode.LARGE).columns == 2)
                check(wide(1360).feedGridColumns == 4 && wide(1000).feedGridColumns == 3)
            } finally {
                loader.close()
                node.close()
                delay(200)
            }
        }
    }

    /** 纯数据夹具 + 合成封面 + 卡片版式规格门禁。 */
    @Test
    fun fixtureDistributionAndLayoutSpecsMatchSpec() {
        val titles = DesignFixtureData.titles
        // 每档精确字数样本必须存在，且每条标题长度都落在 5 档真实分布内。
        for (tier in DesignFixtureData.titleLengthTiers) {
            assertTrue(titles.any { it.length == tier }, "缺少 $tier 字标题样本：$titles")
        }
        assertTrue(titles.all { it.length in DesignFixtureData.titleLengthTiers }, "存在档位外标题长度：${titles.map { it.length }}")

        val sortedLengths = titles.map { it.length }.sorted()
        val median = (sortedLengths[5] + sortedLengths[6]) / 2.0
        assertEquals(39.0, median, "标题中位数应为真实中位 39 字")
        assertEquals(45, sortedLengths[8], "标题 P75 位置应为 45 字")

        val items = DesignFixtureData.feedItems(listOf("http://localhost/1.jpg"))
        assertTrue(items.mapNotNull { it.author }.any { it.length in 8..10 }, "缺少 8–10 字长作者")
        val nonEmptyCategories = items.flatMap { it.categories }
        assertTrue(nonEmptyCategories.isNotEmpty() && nonEmptyCategories.all { it.length in 4..6 }, "分类长度应全为 4–6 字：$nonEmptyCategories")
        val hotRatio = items.count { it.hot }.toDouble() / items.size
        assertTrue(hotRatio in 0.50..0.60, "HOT 占比应在 50–60%：$hotRatio")
        assertTrue(items.any { it.coverUrl == null && it.author == null && it.categories.isEmpty() }, "应含无封面/无作者/无分类边界样本")
        assertTrue(DesignFixtureData.readIds.isNotEmpty() && items.map { it.id }.containsAll(DesignFixtureData.readIds))

        val detail = DesignFixtureData.detailUiState(listOf("http://localhost/1.jpg"), commentsOpen = true)
        assertTrue(detail.detail!!.tags.size >= 2, "详情应保留标签样本")
        val comments = detail.comments!!.items
        assertTrue(comments.any { it.isGod }, "评论应含神评样本")
        assertTrue(comments.any { it.children.isNotEmpty() }, "评论应含回复样本")
        assertTrue(comments.size > 3, "根评论超过预览上限以展示展开入口")

        // 卡片纯规格函数
        PostTileStyle.entries.forEach { style ->
            assertEquals(1.5f, style.spec().aspectRatio, "封面比统一 3:2 (1.5)，实际 $style")
        }
        assertEquals(true, PostTileStyle.PHONE.spec().hideCategory, "PHONE 子卡隐藏分类")
        assertEquals(3, PostTileStyle.PHONE.spec().titleMaxLines)
        assertEquals(false, PostTileStyle.PHONE_FEATURED.spec().hideCategory)
        assertEquals(3, PostTileStyle.PHONE_FEATURED.spec().titleMaxLines)
        assertEquals(3, PostTileStyle.WIDE.spec().titleMaxLines)
        assertEquals(2, PostRowStyle.PHONE.spec().titleMaxLines)

        // 合成封面：10 张不同、可解码、1200×800 JPEG，且生成器确定性可复现。
        val generated = LandscapeFixtureImages.allJpegBytes()
        assertEquals(10, generated.size)
        assertEquals(10, generated.map { it.contentHashCode() }.toSet().size, "10 张合成风景必须互不相同")
        generated.forEach { bytes ->
            val decoded = assertNotNull(ImageIO.read(bytes.inputStream()))
            assertEquals(LandscapeFixtureImages.WIDTH, decoded.width)
            assertEquals(LandscapeFixtureImages.HEIGHT, decoded.height)
        }
        assertTrue(LandscapeFixtureImages.jpegBytes(0).contentEquals(generated[0]), "合成封面生成必须确定性")
    }

    /** 缺图 / 64 字长标题 / 1.6 大字体在静态非 Lazy 卡片上的独立尺寸与语义门禁。 */
    @Test
    fun staticCardsWithMissingCoverAndLongTitlesStayInBounds(): Unit = runBlocking {
        withContext(Dispatchers.Main) {
            val node = LocalNode()
            val covers = DesignSceneSupport.serveCovers(node)
            val loader = ArticleImageLoader(PlatformContext.INSTANCE, setOf(node.origin.toString()))
            try {
                val combos = listOf(
                    Triple(320, 1.0f, 2), // 24 字长标题行 + 64 字边界
                    Triple(360, 1.3f, 1),
                    Triple(400, 1.6f, 0),
                )
                for ((width, fontScale, readIdx) in combos) {
                    val items = DesignFixtureData.feedItems(covers)
                    val longTitle = items.first { it.title.length == 64 }
                    val missingCover = items.last() // coverUrl == null, author == null, categories empty
                    val readItem = items[readIdx].copy(id = "p$readIdx")
                    val scene = ImageComposeScene(
                        width, 1100,
                        density = Density(1f, fontScale),
                        coroutineContext = Dispatchers.Main,
                    ) {
                        AppTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                            Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
                                PostListRow(
                                    post = longTitle,
                                    imageLoader = loader,
                                    onClick = {},
                                    style = PostRowStyle.PHONE,
                                )
                                PostListRow(
                                    post = missingCover,
                                    imageLoader = loader,
                                    onClick = {},
                                    style = PostRowStyle.PHONE,
                                )
                                PostListRow(
                                    post = readItem,
                                    imageLoader = loader,
                                    onClick = {},
                                    style = PostRowStyle.PHONE,
                                    isRead = true,
                                )
                            }
                        }
                    }
                    try {
                        var root: SemanticsNode? = null
                        repeat(8) { frame ->
                            scene.render((frame + 1) * 160_000_000L).close()
                            root = scene.semanticsOwners.firstOrNull()?.rootSemanticsNode
                            delay(35)
                        }
                        val r = assertNotNull(root)
                        for (title in listOf(longTitle.title, missingCover.title, readItem.title)) {
                            val textNode = assertNotNull(SemanticsQuery.findByText(r, title), "标题未出现在语义树：$title")
                            val card = clickableAncestor(textNode) ?: error("缺少卡片可点击容器：$title")
                            assertTrue(
                                card.boundsInRoot.left >= 12f - 1f && card.boundsInRoot.right <= width - 12f + 1f,
                                "静态卡片水平越界 width=$width fontScale=$fontScale bounds=${card.boundsInRoot}",
                            )
                            assertTrue(card.boundsInRoot.height >= 40f, "卡片热区高度异常：${card.boundsInRoot.height}")
                            assertTrue(textNode.boundsInRoot.left >= -1f && textNode.boundsInRoot.right <= width + 1f, "文字节点越界：${textNode.boundsInRoot}")
                        }
                        val hasReadState = findAll(r).any { node ->
                            SemanticsProperties.StateDescription in node.config && node.config[SemanticsProperties.StateDescription] == "已读"
                        }
                        assertTrue(hasReadState, "已读卡片应暴露 stateDescription=已读")
                    } finally {
                        scene.close()
                        delay(40)
                    }
                }
            } finally {
                loader.close()
                node.close()
                delay(150)
            }
        }
    }

    private fun findAll(node: SemanticsNode): List<SemanticsNode> =
        listOf(node) + node.children.flatMap(::findAll)

    private fun clickableAncestor(node: SemanticsNode): SemanticsNode? {
        var current: SemanticsNode? = node
        while (current != null) {
            if (SemanticsActions.OnClick in current.config) return current
            current = current.parent
        }
        return null
    }

    private fun renderOnly(width: Int, height: Int, fontScale: Float = 1f, content: @Composable () -> Unit) {
        val scene = ImageComposeScene(width, height, density = Density(1f, fontScale), coroutineContext = Dispatchers.Main) {
            AppTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) { content() }
        }
        try {
            var nanos = 0L
            repeat(4) {
                nanos += 200_000_000L
                scene.render(nanos).close()
                runBlocking { delay(40) }
            }
        } finally {
            scene.close()
            runBlocking { delay(60) }
        }
    }

    // ---- scene helpers -------------------------------------------------------

    private fun shot(path: Path, width: Int, height: Int, dark: Boolean = false, content: @Composable () -> Unit) {
        val mode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT
        val scene = ImageComposeScene(width, height, coroutineContext = Dispatchers.Main) {
            AppTheme(themeMode = mode, dynamicColor = false) { content() }
        }
        try {
            var nanos = 0L
            repeat(9) {
                nanos += 160_000_000L
                val image = scene.render(nanos)
                if (it == 8) {
                    val data = image.encodeToData(EncodedImageFormat.PNG) ?: error("encode failed")
                    Files.write(path, data.bytes)
                }
                image.close()
                runBlocking { delay(55) }
            }
        } finally {
            scene.close()
        }
    }

    private fun wide(width: Int) = DesignSceneSupport.wide(width)
    private fun compact(width: Int, fontScale: Float = 1f) = DesignSceneSupport.compact(width, fontScale)

    @Composable
    private fun detailScreen(
        width: Int,
        fontScale: Float,
        commentsOpen: Boolean,
        withVideo: Boolean,
        loader: ArticleImageLoader,
        covers: List<String>,
    ) {
        DetailScreen(
            listState = rememberLazyListState(),
            state = DesignFixtureData.detailUiState(covers, commentsOpen = commentsOpen, withVideo = withVideo),
            windowLayout = DesignSceneSupport.wide(width, fontScale),
            imageLoader = loader,
            snackbarHostState = remember { SnackbarHostState() },
            selectVideoUrl = { "" },
            onAction = {},
        )
    }

    @Composable
    private fun shell(
        width: Int,
        destination: TopDestination = TopDestination.FEED,
        primary: Boolean = true,
        fontScale: Float = 1f,
        content: @Composable () -> Unit,
    ) {
        DesignSceneSupport.shell(width, fontScale, destination, primary, content)
    }
}
