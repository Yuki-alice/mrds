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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import coil3.PlatformContext
import com.app.mrds.core.LocalNode
import com.app.mrds.core.SemanticsQuery
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.AppPreferences
import com.app.mrds.core.model.FeedCardMode
import com.app.mrds.core.ui.adaptive.TopDestination
import com.app.mrds.core.ui.theme.AppTheme
import com.app.mrds.feature.detail.presentation.DetailScreen
import com.app.mrds.feature.settings.navigation.SettingsSection
import com.app.mrds.feature.settings.presentation.SettingsScreen
import com.app.mrds.feature.settings.presentation.SettingsSideDirectoryMinContentWidth
import com.app.mrds.feature.settings.presentation.SettingsUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.jetbrains.skia.EncodedImageFormat
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.fail

internal enum class MatrixSceneKind(val label: String) {
    PHONE_LIST("phone-list"),
    PHONE_GRID("phone-grid"),
    WIDE_GRID("wide-grid"),
    WIDE_LIST("wide-list"),
    SPLIT_COLUMN("split-column"),
    SPLIT_DUO("split-duo"),
    DETAIL("detail"),
    COMMENTS("comments"),
    SEARCH("search"),
    SETTINGS_APPEARANCE("settings-appearance"),
    SETTINGS_READING("settings-reading"),
    DOWNLOAD("download"),
}

internal data class MatrixCase(
    val kind: MatrixSceneKind,
    val width: Int,
    val fontScale: Float,
    val theme: MatrixTheme,
    val savePng: Boolean = false,
) {
    val height: Int
        get() = when {
            width < 600 -> 872
            width < 1200 -> 840
            else -> 888
        }

    val id: String
        get() = "${kind.label}-${width}-fs${fontScale}-${theme.label}"
}

/**
 * P3-0 截图矩阵与视觉回归门禁：
 * 覆盖 320/360/400/700/938/1147/1360 × fontScale 1.0/1.3/1.6 × 4 组代表主题与 12 类场景代表。
 * 只断言不被 Lazy 视口自然裁剪的 chrome（顶栏、底栏、阅读工具栏、分段组、搜索栏、非 Lazy 卡片）
 * 的水平边界、热区高度与标签/分段组不重叠；Lazy 列表条目只断言水平方向不越界。
 */
@OptIn(ExperimentalComposeUiApi::class)
class DesignMatrixTest {

    @Test
    fun matrixPlanCoversRequiredWidthsScalesAndThemes() {
        val cases = matrixCases()
        assertTrue(cases.size in 35..60, "矩阵场景规模应在 35–60：${cases.size}")
        val requiredWidths = setOf(320, 360, 400, 700, 938, 1147, 1360)
        assertTrue(cases.map { it.width }.containsAll(requiredWidths), "缺少必需宽度：${cases.map { it.width }.toSet()}")
        for (scale in listOf(1.0f, 1.3f, 1.6f)) {
            val count = cases.count { it.fontScale == scale }
            assertTrue(count >= 8, "fontScale=$scale 场景过少：$count")
        }
        for (theme in MatrixTheme.entries) {
            val count = cases.count { it.theme == theme }
            assertTrue(count >= 8, "主题 $theme 场景过少：$count")
        }
        for (kind in MatrixSceneKind.entries) {
            assertTrue(cases.any { it.kind == kind }, "缺少场景类型：$kind")
        }
    }

    @Test
    fun renderMatrixAndAssertChromeLayout(): Unit = runBlocking {
        withContext(Dispatchers.Main) {
            val outDir = Path.of("build", "design-shots", "matrix").toAbsolutePath()
            Files.createDirectories(outDir)
            val node = LocalNode()
            val covers = DesignSceneSupport.serveCovers(node)
            val loader = ArticleImageLoader(PlatformContext.INSTANCE, setOf(node.origin.toString()))
            val failures = mutableListOf<String>()
            val passed = mutableListOf<String>()
            val startMs = System.currentTimeMillis()
            try {
                covers.forEach { runCatching { loader.load(it, 960) } }
                for (case in matrixCases()) {
                    runCase(case, outDir, loader, covers, failures, passed)
                }
            } finally {
                loader.close()
                node.close()
                delay(200)
            }
            val elapsedSec = (System.currentTimeMillis() - startMs) / 1000.0
            val report = buildString {
                appendLine("# P3-0 设计矩阵运行报告")
                appendLine()
                appendLine("- 场景组合：${matrixCases().size}，通过：${passed.size}，失败：${failures.size}，耗时：${elapsedSec}s")
                appendLine("- 代表缩略图 PNG 写入 `shared/build/design-shots/matrix/`；通过用例无落盘 PNG（失败必落盘）。")
                appendLine()
                if (failures.isNotEmpty()) {
                    appendLine("## 失败组合与原因")
                    failures.forEach { appendLine("- $it") }
                    appendLine()
                }
                appendLine("## 通过组合")
                passed.forEach { appendLine("- $it") }
            }
            Files.writeString(outDir.resolve("matrix-report.md"), report)
            println("matrix done in ${elapsedSec}s: passed=${passed.size}, failed=${failures.size} -> $outDir")
            if (failures.isNotEmpty()) {
                fail(
                    buildString {
                        appendLine("Matrix 失败 ${failures.size}/${matrixCases().size} 个组合（详见 $outDir/matrix-report.md）：")
                        failures.take(20).forEach { appendLine("  * $it") }
                    },
                )
            }
        }
    }

    private suspend fun runCase(
        case: MatrixCase,
        outDir: Path,
        loader: ArticleImageLoader,
        covers: List<String>,
        failures: MutableList<String>,
        passed: MutableList<String>,
    ) {
        val scene = ImageComposeScene(
            case.width, case.height,
            density = Density(density = 1f, fontScale = case.fontScale),
            coroutineContext = Dispatchers.Main,
        ) {
            DesignSceneSupport.theme(case.theme) { SceneContent(case, loader, covers) }
        }
        try {
            var nanos = 0L
            val maxFrames = if (case.kind == MatrixSceneKind.COMMENTS) 24 else 10
            repeat(maxFrames) { frame ->
                nanos += 150_000_000L
                scene.render(nanos).close()
                delay(if (frame < 4) 45 else 35)
                // 底部面板等动画稳定后提前进入断言阶段，减少无意义等待。
                if (frame >= 7 && case.kind != MatrixSceneKind.COMMENTS) return@repeat
            }
            // 额外推进若干帧让弹簧/淡入/图片动画收尾（不编码中间帧）。
            val extraFrames = if (case.savePng || case.kind == MatrixSceneKind.COMMENTS) 6 else 2
            var lastImage = scene.render(nanos)
            repeat(extraFrames) {
                nanos += 150_000_000L
                lastImage.close()
                lastImage = scene.render(nanos)
                delay(35)
            }
            try {
                val roots = scene.semanticsOwners.mapNotNull { it.rootSemanticsNode }
                assertSceneLayout(case, roots)
                if (case.savePng) {
                    val data = lastImage.encodeToData(EncodedImageFormat.PNG) ?: error("PNG 编码失败")
                    Files.write(outDir.resolve("${case.id}.png"), data.bytes)
                }
                passed.add("${case.id} (scene=${case.height}dp, theme=${case.theme.label})")
            } finally {
                lastImage.close()
            }
        } catch (t: Throwable) {
            val pngName = "failure-${case.id}.png"
            runCatching {
                val snap = scene.render(9_999_999_999L)
                val data = snap.encodeToData(EncodedImageFormat.PNG)
                if (data != null) Files.write(outDir.resolve(pngName), data.bytes)
                snap.close()
            }
            failures.add("${case.id}: ${t.message?.lineSequence()?.firstOrNull() ?: t.toString()} (png=$pngName)")
        } finally {
            scene.close()
            delay(45)
        }
    }

    @Composable
    private fun SceneContent(case: MatrixCase, loader: ArticleImageLoader, covers: List<String>) {
        val layout = DesignSceneSupport.wide(case.width, case.fontScale)
        when (case.kind) {
            MatrixSceneKind.PHONE_LIST -> DesignSceneSupport.shell(case.width, case.fontScale, TopDestination.FEED, primary = true) {
                DesignSceneSupport.feedScreen(case.width, case.fontScale, FeedCardMode.COMPACT, loader, covers)
            }
            MatrixSceneKind.PHONE_GRID -> DesignSceneSupport.shell(case.width, case.fontScale, TopDestination.FEED, primary = true) {
                DesignSceneSupport.feedScreen(case.width, case.fontScale, FeedCardMode.LARGE, loader, covers)
            }
            MatrixSceneKind.WIDE_GRID -> DesignSceneSupport.shell(case.width, case.fontScale, TopDestination.FEED, primary = true) {
                DesignSceneSupport.feedScreen(case.width, case.fontScale, FeedCardMode.LARGE, loader, covers)
            }
            MatrixSceneKind.WIDE_LIST -> DesignSceneSupport.shell(case.width, case.fontScale, TopDestination.FEED, primary = true) {
                DesignSceneSupport.feedScreen(case.width, case.fontScale, FeedCardMode.COMPACT, loader, covers)
            }
            MatrixSceneKind.SPLIT_COLUMN -> {
                val cardMode = if (layout.detailSplit == com.app.mrds.core.ui.adaptive.DetailSplitMode.DUO) {
                    FeedCardMode.COMPACT
                } else {
                    FeedCardMode.LARGE
                }
                DesignSceneSupport.splitScreen(case.width, case.fontScale, loader, covers, comments = false, cardMode = cardMode)
            }
            MatrixSceneKind.SPLIT_DUO -> {
                DesignSceneSupport.splitScreen(case.width, case.fontScale, loader, covers, comments = false, cardMode = FeedCardMode.LARGE)
            }
            MatrixSceneKind.DETAIL -> DesignSceneSupport.shell(case.width, case.fontScale, TopDestination.FEED, primary = case.width >= 600) {
                DetailScreen(
                    listState = rememberLazyListState(),
                    state = DesignFixtureData.detailUiState(covers, commentsOpen = false, withVideo = false),
                    windowLayout = layout,
                    imageLoader = loader,
                    snackbarHostState = remember { SnackbarHostState() },
                    selectVideoUrl = { "" },
                    onAction = {},
                )
            }
            MatrixSceneKind.COMMENTS -> DesignSceneSupport.shell(case.width, case.fontScale, TopDestination.FEED, primary = case.width >= 600) {
                DetailScreen(
                    listState = rememberLazyListState(),
                    state = DesignFixtureData.detailUiState(covers, commentsOpen = true, withVideo = false),
                    windowLayout = layout,
                    imageLoader = loader,
                    snackbarHostState = remember { SnackbarHostState() },
                    selectVideoUrl = { "" },
                    onAction = {},
                )
            }
            MatrixSceneKind.SEARCH -> DesignSceneSupport.shell(case.width, case.fontScale, TopDestination.FEED, primary = case.width >= 600) {
                DesignSceneSupport.searchScreen(case.width, case.fontScale, loader, covers)
            }
            MatrixSceneKind.SETTINGS_APPEARANCE, MatrixSceneKind.SETTINGS_READING -> {
                val section = if (case.kind == MatrixSceneKind.SETTINGS_APPEARANCE) SettingsSection.APPEARANCE else SettingsSection.READING
                DesignSceneSupport.shell(case.width, case.fontScale, TopDestination.PROFILE, primary = case.width >= 600) {
                    SettingsScreen(
                        state = SettingsUiState(
                            preferences = AppPreferences(dynamicColor = false),
                            selectedSection = section,
                            showingDetailOnCompact = layout.contentWidthDp < SettingsSideDirectoryMinContentWidth,
                        ),
                        windowLayout = layout,
                        snackbarHostState = remember { SnackbarHostState() },
                        onAction = {},
                        availableStorageBytes = 42_600_000_000L,
                    )
                }
            }
            MatrixSceneKind.DOWNLOAD -> DesignSceneSupport.shell(case.width, case.fontScale, TopDestination.DOWNLOAD, primary = true) {
                DesignSceneSupport.downloadScreen(loader, covers)
            }
        }
    }

    private fun assertSceneLayout(case: MatrixCase, roots: List<SemanticsNode>) {
        assertTrue(roots.isNotEmpty(), "${case.id}: 无语义根节点")
        val allNodes = roots.flatMap(::descendants)
        val widthF = case.width.toFloat()
        val hasRail = case.width >= 600
        val contentLeft = if (hasRail) 82f else 0f
        val contentRight = widthF

        fun nodesByDesc(desc: String): List<SemanticsNode> = allNodes.filter { node ->
            SemanticsProperties.ContentDescription in node.config &&
                node.config[SemanticsProperties.ContentDescription].any { it == desc }
        }

        fun assertChromeInBounds(
            label: String,
            nodes: List<SemanticsNode>,
            minLeft: Float,
            maxRight: Float,
            minHeight: Float = 40f,
            useClickable: Boolean = true,
        ) {
            assertTrue(nodes.isNotEmpty(), "${case.id}: 缺少 chrome 控件 $label")
            for (node in nodes) {
                val target = if (useClickable) (clickableAncestor(node) ?: node) else node
                val b = target.boundsInRoot
                assertTrue(
                    b.left >= minLeft - 1f && b.right <= maxRight + 1f,
                    "${case.id}: $label 水平越界 [$minLeft, $maxRight] -> bounds=$b",
                )
                assertTrue(b.width > 0f && b.height >= minHeight - 0.5f, "${case.id}: $label 热区高度不足 ($minHeight)：bounds=$b")
            }
        }

        // M3 SegmentedButton 相邻段重叠 1dp 共享描边，只有交叠明显大于描边才算重叠问题。
        fun assertNoSignificantOverlap(label: String, nodes: List<SemanticsNode>) {
            val rects = nodes.map { (clickableAncestor(it) ?: it).boundsInRoot }.distinct()
            for (i in rects.indices) {
                for (j in i + 1 until rects.size) {
                    val overlapW = (minOf(rects[i].right, rects[j].right) - maxOf(rects[i].left, rects[j].left)).coerceAtLeast(0f)
                    val overlapH = (minOf(rects[i].bottom, rects[j].bottom) - maxOf(rects[i].top, rects[j].top)).coerceAtLeast(0f)
                    assertTrue(
                        overlapW <= 2f || overlapH <= 2f,
                        "${case.id}: $label 控件互相重叠：${rects[i]} vs ${rects[j]}",
                    )
                }
            }
        }

        fun assertModeSwitch(grid: Boolean, enabled: Boolean, right: Float) {
            val target = if (grid) "切换到紧凑列表" else "切换到大图卡片"
            val controls = nodesByDesc("切换到紧凑列表") + nodesByDesc("切换到大图卡片")
            assertTrue(controls.size == (if (enabled) 1 else 0), "${case.id}: 视图切换入口数量异常")
            if (enabled) assertChromeInBounds(target, nodesByDesc(target), contentLeft, right, minHeight = 48f)
        }

        when (case.kind) {
            MatrixSceneKind.PHONE_LIST, MatrixSceneKind.PHONE_GRID,
            MatrixSceneKind.WIDE_GRID, MatrixSceneKind.WIDE_LIST,
            -> {
                assertChromeInBounds("全部频道", nodesByDesc("全部频道"), contentLeft, contentRight)
                assertChromeInBounds("搜索文章", nodesByDesc("搜索文章"), contentLeft, contentRight)
                assertModeSwitch(
                    grid = case.kind == MatrixSceneKind.PHONE_GRID || case.kind == MatrixSceneKind.WIDE_GRID,
                    enabled = true,
                    right = contentRight,
                )
                assertTrue(roots.any { SemanticsQuery.findByText(it, "HOT") != null }, "${case.id}: 首帖缺少 HOT 徽标")
                // Lazy 卡片只断言水平方向边界（不断言被 Lazy 视口裁剪的纵向边界）。
                val visibleCardTitles = DesignFixtureData.titles.filter { t ->
                    roots.any { SemanticsQuery.findByText(it, t) != null }
                }
                assertTrue(visibleCardTitles.isNotEmpty(), "${case.id}: 首张卡片标题未组合")
                for (title in visibleCardTitles) {
                    for (r in roots) {
                        val textNode = SemanticsQuery.findByText(r, title) ?: continue
                        if (case.kind == MatrixSceneKind.PHONE_LIST || case.kind == MatrixSceneKind.WIDE_LIST) {
                            val results = mutableListOf<TextLayoutResult>()
                            val measure = textNode.config[SemanticsActions.GetTextLayoutResult].action
                            assertTrue(measure?.invoke(results) == true && results.single().lineCount <= 2,
                                "${case.id}: 列表标题超过两行或无排版结果")
                        }
                        val card = clickableAncestor(textNode) ?: continue
                        assertTrue(
                            card.boundsInRoot.left >= contentLeft - 1f && card.boundsInRoot.right <= contentRight + 1f,
                            "${case.id}: Lazy 卡片水平越界 title=$title bounds=${card.boundsInRoot}",
                        )
                    }
                }
                if (case.width < 600) {
                    // 紧凑底栏：一级目的地 chrome 不越出底栏与窗口（排除页头同名「首页」纯文本）。
                    for (label in listOf("首页", "下载", "我的")) {
                        val navTexts = allNodes.filter { node ->
                            SemanticsProperties.Text in node.config &&
                                node.config[SemanticsProperties.Text].any { it.text == label } &&
                                clickableAncestor(node) != null
                        }
                        val node = navTexts.firstOrNull()
                        assertTrue(node != null, "${case.id}: 底栏缺少 $label")
                        val item = clickableAncestor(node!!) ?: node
                        val b = item.boundsInRoot
                        assertTrue(b.left >= -1f && b.right <= widthF + 1f && b.bottom <= case.height + 1f, "${case.id}: 底栏 $label 越界 $b")
                        assertTrue(b.height >= 40f, "${case.id}: 底栏 $label 热区过低 $b")
                    }
                }
            }

            MatrixSceneKind.SPLIT_COLUMN, MatrixSceneKind.SPLIT_DUO -> {
                val layout = DesignSceneSupport.wide(case.width, case.fontScale)
                val cardMode = if (case.kind == MatrixSceneKind.SPLIT_DUO) {
                    FeedCardMode.LARGE
                } else if (layout.detailSplit == com.app.mrds.core.ui.adaptive.DetailSplitMode.DUO) {
                    FeedCardMode.COMPACT
                } else {
                    FeedCardMode.LARGE
                }
                val paneWidth = layout.splitFor(cardMode).paneWidthDp.toFloat()
                val leftPaneRight = contentLeft + paneWidth
                val detailLeft = leftPaneRight + 1f
                assertTrue(
                    (case.kind == MatrixSceneKind.SPLIT_COLUMN && paneWidth == 374f) ||
                        (case.kind == MatrixSceneKind.SPLIT_DUO && paneWidth == 584f),
                    "${case.id}: 分栏左栏宽度异常 $paneWidth",
                )
                // 左栏页头按钮必须留在左栏窗格内，不溢出到正文栏。
                assertModeSwitch(
                    grid = case.kind == MatrixSceneKind.SPLIT_DUO,
                    enabled = layout.detailSplit == com.app.mrds.core.ui.adaptive.DetailSplitMode.DUO,
                    right = leftPaneRight,
                )
                for (desc in listOf("全部频道", "搜索文章")) {
                    val paneNodes = nodesByDesc(desc).filter { (clickableAncestor(it) ?: it).boundsInRoot.left < leftPaneRight }
                    assertChromeInBounds("左栏窗格 $desc", paneNodes, contentLeft, leftPaneRight)
                }
                // 右侧正文浮动工具栏与顶栏按钮不得超出正文窗格（悬浮工具栏右缘 <= 窗格右缘）。
                val toolbarDescs = listOf(
                    "取消收藏", "收藏", "移出稍后看", "稍后看", "评论", "关闭评论", "专注阅读",
                    "下载整帖", "下载中，查看或继续下载", "整帖已下载，再次下载", "选择下载内容",
                )
                val toolbarNodes = toolbarDescs.flatMap { desc ->
                    nodesByDesc(desc).filter { (clickableAncestor(it) ?: it).boundsInRoot.left >= detailLeft - 2f }
                }
                assertTrue(toolbarNodes.isNotEmpty(), "${case.id}: 右栏工具栏按钮未找到")
                for (node in toolbarNodes) {
                    val b = (clickableAncestor(node) ?: node).boundsInRoot
                    assertTrue(
                        b.left >= detailLeft - 1f && b.right <= contentRight + 1f,
                        "${case.id}: 右栏工具栏/顶栏控件超出正文窗格 [$detailLeft, $contentRight] -> $b",
                    )
                    assertTrue(b.height >= 40f, "${case.id}: 右栏工具栏热区不足 40：$b")
                }
                // 底部悬浮工具栏按钮之间不重叠（只看位于下半屏的按钮，排除顶栏同名按钮）。
                val bottomBarNodes = toolbarNodes.filter { (clickableAncestor(it) ?: it).boundsInRoot.top > case.height * 0.5f }
                assertNoSignificantOverlap("底部悬浮工具栏", bottomBarNodes)
            }

            MatrixSceneKind.DETAIL, MatrixSceneKind.COMMENTS -> {
                assertChromeInBounds("返回", nodesByDesc("返回"), contentLeft, contentRight, minHeight = 40f)
                assertChromeInBounds("阅读样式", nodesByDesc("阅读样式"), contentLeft, contentRight)
                assertChromeInBounds("更多操作", nodesByDesc("更多操作"), contentLeft, contentRight)
                for (desc in listOf("取消收藏", "收藏", "评论", "关闭评论", "下载整帖", "选择下载内容")) {
                    val found = nodesByDesc(desc)
                    if (found.isNotEmpty()) assertChromeInBounds(desc, found, contentLeft, contentRight)
                }
                val toolbarNodes = listOf("取消收藏", "收藏", "移出稍后看", "稍后看", "评论", "关闭评论", "专注阅读", "选择下载内容", "下载整帖")
                    .flatMap { desc -> nodesByDesc(desc) }
                    .filter { (clickableAncestor(it) ?: it).boundsInRoot.top > case.height * 0.5f }
                assertNoSignificantOverlap("详情底部悬浮工具栏", toolbarNodes)
                if (case.kind == MatrixSceneKind.COMMENTS) {
                    assertChromeInBounds("评论面板关闭按钮", nodesByDesc("关闭评论"), 0f, widthF)
                    assertTrue(
                        roots.any { SemanticsQuery.findByText(it, "神评") != null },
                        "${case.id}: 评论打开后未找到神评徽标",
                    )
                } else {
                    assertTrue(
                        roots.any { SemanticsQuery.findByText(it, "江之电") != null },
                        "${case.id}: 详情标签未渲染",
                    )
                }
            }

            MatrixSceneKind.SEARCH -> {
                assertChromeInBounds("搜索页返回", nodesByDesc("返回"), contentLeft, contentRight, minHeight = 40f)
                assertChromeInBounds("清除搜索词", nodesByDesc("清除"), contentLeft, contentRight)
                // 排除 SearchTopBar 标题「搜索」纯文本，只取可点击 TextButton。
                val searchTexts = allNodes.filter { node ->
                    SemanticsProperties.Text in node.config &&
                        node.config[SemanticsProperties.Text].any { it.text == "搜索" } &&
                        clickableAncestor(node) != null
                }
                assertChromeInBounds("搜索提交按钮", searchTexts, contentLeft, contentRight)
                val editable = allNodes.filter { SemanticsProperties.EditableText in it.config }
                assertTrue(editable.isNotEmpty(), "${case.id}: 未找到搜索输入框 EditableText")
                for (e in editable) {
                    assertTrue(e.boundsInRoot.left >= contentLeft - 1f && e.boundsInRoot.right <= contentRight + 1f, "${case.id}: 搜索输入框越界 ${e.boundsInRoot}")
                }
                val submitBounds = (clickableAncestor(searchTexts.first()) ?: searchTexts.first()).boundsInRoot
                val clearNode = nodesByDesc("清除").firstOrNull()
                if (clearNode != null) {
                    val clearBounds = (clickableAncestor(clearNode) ?: clearNode).boundsInRoot
                    assertTrue(!submitBounds.overlaps(clearBounds), "${case.id}: 清除按钮与搜索按钮重叠 $clearBounds vs $submitBounds")
                }
            }

            MatrixSceneKind.SETTINGS_APPEARANCE, MatrixSceneKind.SETTINGS_READING -> {
                val layout = DesignSceneSupport.wide(case.width, case.fontScale)
                val twoPane = layout.contentWidthDp >= SettingsSideDirectoryMinContentWidth
                val detailLeft = if (twoPane) contentLeft + 395f + 1f else contentLeft
                assertChromeInBounds("设置返回", nodesByDesc("返回"), contentLeft, contentRight)

                val groups: List<Pair<String, List<String>>> = if (case.kind == MatrixSceneKind.SETTINGS_APPEARANCE) {
                    listOf("默认布局" to listOf("网格", "列表"))
                } else {
                    listOf(
                        "正文字号" to listOf("小", "标准", "大号", "特大"),
                        "宽屏正文最大行宽" to listOf("600 dp", "640 dp", "680 dp", "720 dp"),
                        "阅读进度恢复" to listOf("轻提示恢复", "自动恢复"),
                        "长图双击放大" to listOf("2.0×", "2.5×", "3.5×"),
                    )
                }
                var checkedGroups = 0
                for ((groupLabel, options) in groups) {
                    val labelNode = roots.firstNotNullOfOrNull { SemanticsQuery.findByText(it, groupLabel) }
                    assertTrue(labelNode != null, "${case.id}: 缺少设置项标签 $groupLabel")
                    // 设置在非 Lazy 的 verticalScroll Column 内，完全落在滚动视口以下的组 bounds/touchBounds
                    // 会收敛为空 Rect(0,0,0,0)（属于正常滚出首屏，不是越界 Bug）；跳过完全离屏组，仅断言首屏内或半露组。
                    val firstOpt = roots.firstNotNullOfOrNull { SemanticsQuery.findByText(it, options.first()) }
                    assertTrue(firstOpt != null, "${case.id}: 缺少分段按钮 ${options.first()}（组 $groupLabel）")
                    val firstBounds = (clickableAncestor(firstOpt!!) ?: firstOpt).touchBoundsInRoot
                    if (firstBounds.width <= 0f) continue
                    checkedGroups++
                    val labelBounds = labelNode!!.touchBoundsInRoot
                    if (labelBounds.width > 0f) {
                        assertTrue(
                            labelBounds.left >= detailLeft - 1f && labelBounds.right <= contentRight + 1f,
                            "${case.id}: 设置标签越界 $groupLabel bounds=$labelBounds",
                        )
                    }
                    val segmentNodes = mutableListOf<SemanticsNode>()
                    for (option in options) {
                        val optNode = roots.firstNotNullOfOrNull { SemanticsQuery.findByText(it, option) }
                        assertTrue(optNode != null, "${case.id}: 缺少分段按钮 $option（组 $groupLabel）")
                        val clickable = clickableAncestor(optNode!!) ?: optNode
                        segmentNodes.add(clickable)
                        val b = clickable.touchBoundsInRoot
                        assertTrue(
                            b.left >= detailLeft - 1f && b.right <= contentRight + 1f,
                            "${case.id}: 分段按钮 $option 超出设置正文窗格 [$detailLeft, $contentRight] -> $b",
                        )
                        assertTrue(b.height >= 40f, "${case.id}: 分段按钮 $option 热区高度 <40：$b")
                        assertTrue(!labelBounds.overlaps(b), "${case.id}: 标签「$groupLabel」与分段按钮「$option」重叠：$labelBounds vs $b")
                    }
                    assertNoSignificantOverlap("分段组 $groupLabel", segmentNodes)
                }
                val minChecked = if (case.kind == MatrixSceneKind.SETTINGS_READING) 2 else 1
                assertTrue(checkedGroups >= minChecked, "${case.id}: 首屏实际受检分段组过少：$checkedGroups")
            }

            MatrixSceneKind.DOWNLOAD -> {
                assertChromeInBounds("下载搜索", nodesByDesc("搜索下载内容"), contentLeft, contentRight)
                assertChromeInBounds("下载设置", nodesByDesc("下载设置"), contentLeft, contentRight)
                assertChromeInBounds("下载排序", nodesByDesc("排序"), contentLeft, contentRight)
                for (tabLabel in listOf("已下载", "下载中")) {
                    val tabTexts = allNodes.filter { node ->
                        SemanticsProperties.Text in node.config &&
                            node.config[SemanticsProperties.Text].any { it.text == tabLabel } &&
                            clickableAncestor(node) != null
                    }
                    assertChromeInBounds("下载 Tab $tabLabel", tabTexts, contentLeft, contentRight, minHeight = 40f)
                }
                // 首个 FilterChip（不在横向滚动裁剪区之外）水平不越界。
                val allChipNodes = allNodes.filter { node ->
                    SemanticsProperties.Text in node.config &&
                        node.config[SemanticsProperties.Text].any { it.text == "全部" } &&
                        SemanticsProperties.Selected in node.config
                }
                assertTrue(allChipNodes.isNotEmpty(), "${case.id}: 未找到已下载 FilterChip")
                for (chip in allChipNodes) {
                    val b = (clickableAncestor(chip) ?: chip).boundsInRoot
                    assertTrue(b.left >= contentLeft - 1f && b.right <= contentRight + 1f, "${case.id}: FilterChip 越界 $b")
                    assertTrue(b.height >= 32f, "${case.id}: FilterChip 高度异常 $b")
                }
            }
        }
    }

    private fun descendants(node: SemanticsNode): List<SemanticsNode> =
        listOf(node) + node.children.flatMap(::descendants)

    private fun clickableAncestor(node: SemanticsNode): SemanticsNode? {
        var current: SemanticsNode? = node
        while (current != null) {
            if (SemanticsActions.OnClick in current.config) return current
            current = current.parent
        }
        return null
    }

    private fun matrixCases(): List<MatrixCase> {
        val G = MatrixTheme.GREEN_LIGHT
        val B = MatrixTheme.BLUE_DARK
        val C = MatrixTheme.CLAY_LIGHT
        val A = MatrixTheme.AMOLED_DARK
        return listOf(
            // 手机宽度（320 / 360 / 400）
            MatrixCase(MatrixSceneKind.PHONE_LIST, 320, 1.0f, G),
            MatrixCase(MatrixSceneKind.PHONE_GRID, 320, 1.0f, C, savePng = true),
            MatrixCase(MatrixSceneKind.SETTINGS_APPEARANCE, 320, 1.0f, G),
            MatrixCase(MatrixSceneKind.DOWNLOAD, 320, 1.0f, B),
            MatrixCase(MatrixSceneKind.COMMENTS, 320, 1.0f, A),
            MatrixCase(MatrixSceneKind.PHONE_GRID, 360, 1.0f, G),
            MatrixCase(MatrixSceneKind.PHONE_LIST, 360, 1.3f, B, savePng = true),
            MatrixCase(MatrixSceneKind.DETAIL, 360, 1.3f, C),
            MatrixCase(MatrixSceneKind.SEARCH, 360, 1.3f, G),
            MatrixCase(MatrixSceneKind.SETTINGS_READING, 360, 1.6f, A, savePng = true),
            MatrixCase(MatrixSceneKind.PHONE_GRID, 400, 1.0f, G, savePng = true),
            MatrixCase(MatrixSceneKind.PHONE_LIST, 400, 1.0f, C),
            MatrixCase(MatrixSceneKind.PHONE_GRID, 400, 1.3f, B),
            MatrixCase(MatrixSceneKind.PHONE_GRID, 400, 1.6f, G),
            MatrixCase(MatrixSceneKind.PHONE_LIST, 400, 1.6f, A),
            MatrixCase(MatrixSceneKind.DETAIL, 400, 1.0f, G, savePng = true),
            MatrixCase(MatrixSceneKind.DETAIL, 400, 1.6f, B),
            MatrixCase(MatrixSceneKind.COMMENTS, 400, 1.3f, C, savePng = true),
            MatrixCase(MatrixSceneKind.SEARCH, 400, 1.6f, A),
            MatrixCase(MatrixSceneKind.SETTINGS_APPEARANCE, 400, 1.3f, C),
            MatrixCase(MatrixSceneKind.SETTINGS_READING, 400, 1.0f, G, savePng = true),
            MatrixCase(MatrixSceneKind.DOWNLOAD, 400, 1.3f, G, savePng = true),

            // Medium 与 COLUMN 阈值宽度（700 / 938）
            MatrixCase(MatrixSceneKind.WIDE_LIST, 700, 1.0f, G),
            MatrixCase(MatrixSceneKind.WIDE_GRID, 700, 1.3f, C),
            MatrixCase(MatrixSceneKind.DETAIL, 700, 1.6f, B),
            MatrixCase(MatrixSceneKind.COMMENTS, 700, 1.3f, A, savePng = true),
            MatrixCase(MatrixSceneKind.SETTINGS_APPEARANCE, 700, 1.3f, G),
            MatrixCase(MatrixSceneKind.SETTINGS_READING, 700, 1.6f, C),
            MatrixCase(MatrixSceneKind.DOWNLOAD, 700, 1.0f, B),
            MatrixCase(MatrixSceneKind.WIDE_GRID, 938, 1.0f, C),
            MatrixCase(MatrixSceneKind.WIDE_LIST, 938, 1.3f, B),
            MatrixCase(MatrixSceneKind.SPLIT_COLUMN, 938, 1.0f, G, savePng = true),
            MatrixCase(MatrixSceneKind.SPLIT_COLUMN, 938, 1.3f, A),
            MatrixCase(MatrixSceneKind.DETAIL, 938, 1.6f, C),
            MatrixCase(MatrixSceneKind.SETTINGS_READING, 938, 1.3f, G),

            // DUO 阈值与 Large 宽度（1147 / 1360）
            MatrixCase(MatrixSceneKind.SPLIT_DUO, 1147, 1.0f, G),
            MatrixCase(MatrixSceneKind.SPLIT_COLUMN, 1147, 1.0f, C),
            MatrixCase(MatrixSceneKind.SPLIT_DUO, 1360, 1.0f, G, savePng = true),
            MatrixCase(MatrixSceneKind.SPLIT_DUO, 1360, 1.3f, B),
            MatrixCase(MatrixSceneKind.SPLIT_DUO, 1147, 1.6f, C),
            MatrixCase(MatrixSceneKind.SPLIT_COLUMN, 1360, 1.3f, A),
            MatrixCase(MatrixSceneKind.WIDE_GRID, 1147, 1.3f, B),
            MatrixCase(MatrixSceneKind.WIDE_GRID, 1360, 1.0f, G, savePng = true),
            MatrixCase(MatrixSceneKind.WIDE_LIST, 1360, 1.6f, A),
            MatrixCase(MatrixSceneKind.DETAIL, 1360, 1.0f, C, savePng = true),
            MatrixCase(MatrixSceneKind.COMMENTS, 1360, 1.0f, B, savePng = true),
            MatrixCase(MatrixSceneKind.COMMENTS, 1360, 1.6f, G),
            MatrixCase(MatrixSceneKind.SEARCH, 1360, 1.0f, G),
            MatrixCase(MatrixSceneKind.SEARCH, 1147, 1.6f, C),
            MatrixCase(MatrixSceneKind.SETTINGS_APPEARANCE, 1360, 1.0f, G, savePng = true),
            MatrixCase(MatrixSceneKind.SETTINGS_READING, 1360, 1.3f, B),
            MatrixCase(MatrixSceneKind.SETTINGS_READING, 1147, 1.6f, C),
            MatrixCase(MatrixSceneKind.DOWNLOAD, 1360, 1.0f, G, savePng = true),
            MatrixCase(MatrixSceneKind.DOWNLOAD, 1147, 1.6f, A),
            MatrixCase(MatrixSceneKind.SEARCH, 320, 1.6f, C),
        )
    }
}
