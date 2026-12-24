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
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.app.mrds.core.LocalNode
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.AppPreferences
import com.app.mrds.core.model.ArchiveAssetKind
import com.app.mrds.core.model.Category
import com.app.mrds.core.model.CommentList
import com.app.mrds.core.model.DownloadedMediaItem
import com.app.mrds.core.model.FeedCardMode
import com.app.mrds.core.model.LibraryPost
import com.app.mrds.core.model.OfflineArchive
import com.app.mrds.core.model.PostBlock
import com.app.mrds.core.model.PostComment
import com.app.mrds.core.model.PostDetail
import com.app.mrds.core.model.PostLink
import com.app.mrds.core.model.PostSummary
import com.app.mrds.core.model.ThemeAccent
import com.app.mrds.core.model.ThemeMode
import com.app.mrds.core.ui.adaptive.AdaptiveNavShell
import com.app.mrds.core.ui.adaptive.TopDestination
import com.app.mrds.core.ui.adaptive.WidthBucket
import com.app.mrds.core.ui.adaptive.WindowLayout
import com.app.mrds.core.ui.theme.AppTheme
import com.app.mrds.feature.detail.presentation.DetailScreen
import com.app.mrds.feature.detail.presentation.DetailUiState
import com.app.mrds.feature.download.presentation.DownloadScreen
import com.app.mrds.feature.download.presentation.DownloadUiState
import com.app.mrds.feature.feed.presentation.FeedScreen
import com.app.mrds.feature.feed.presentation.FeedUiState
import com.app.mrds.feature.feed.presentation.toFeedLayout
import com.app.mrds.feature.profile.presentation.ProfileScreen
import com.app.mrds.feature.profile.presentation.ProfileUiState
import com.app.mrds.feature.profile.presentation.model.ProfileShelf
import com.app.mrds.feature.search.presentation.SearchScreen
import com.app.mrds.feature.search.presentation.SearchUiState
import com.app.mrds.feature.settings.presentation.SettingsUiState
import java.nio.file.Files
import java.nio.file.Path

/** 主题代表组合：浅色松绿、海蓝深色、陶土浅色、AMOLED 深色。 */
internal enum class MatrixTheme(
    val label: String,
    val mode: ThemeMode,
    val accent: ThemeAccent,
    val amoled: Boolean,
) {
    GREEN_LIGHT("green-light", ThemeMode.LIGHT, ThemeAccent.GREEN, false),
    BLUE_DARK("blue-dark", ThemeMode.DARK, ThemeAccent.BLUE, false),
    CLAY_LIGHT("clay-light", ThemeMode.LIGHT, ThemeAccent.CLAY, false),
    AMOLED_DARK("amoled-dark", ThemeMode.DARK, ThemeAccent.GREEN, true),
}

/**
 * 真实分布合成数据夹具：
 * - 标题长度精确覆盖 24 / 39 / 45 / 59 / 64 字（中位 39、P75=45）；
 * - 混合 8–10 字长作者与常规作者、4–6 字分类、7/12 ≈ 58% HOT；
 * - 末尾含无封面/无作者/无分类边界样本；首页部分条目已读；
 * - 详情保留标签、神评/作者徽标与楼中楼回复样本。
 */
internal object DesignFixtureData {
    val titles: List<String> = listOf(
        "沿着海岸线，坐一趟江之电：从镰仓到藤泽的十公里慢行记，把星辉别在衣角，吹风散步", // 39
        "雨后的山间小站，只有风声与信号灯，听松涛翻过山坡", // 24
        "浪头落下之前，摄影师在看什么？防水相机里的一次冲浪跟拍，踩过厚厚的落叶，替远方的人看一眼海", // 45
        "荒漠上的公路，通往日落的方向：没有路灯的夜空交给星星，把那些闪光的瞬间串成项链，把这座城市的温柔看个遍，把浪花写进日记", // 59
        "傍晚去海边散步，看潮水慢慢退去，追一场橘子味的云", // 24
        "华灯初上，再走一遍京都二年坂：石板路上的倒影先变蓝，直到路灯亮，闻见青草与泥土", // 39
        "雪线之上，风从哪里来：跟随巡山员走完最后一段林线，把平凡日子过成值得纪念的诗，比想象中还要温柔几分，把月色收进行囊，把地图收起来", // 64
        "雨天的城市，有另一种颜色：玻璃上的霓虹与车灯，让晚风把这一天的疲惫吹散，把沿途故事写给远方", // 45
        "旧书店里的周日下午，纸页的味道比咖啡更浓，让脚步比潮汐更慢一些，把海风装进信封", // 39
        "老街转角的面馆，只开六小时，停在灯塔下，坐到天黑", // 24
        "听见森林醒来的声音：麦克风在树冠层守了整夜，在世界的角落留张明信片，把每一帧风景都收进底片", // 45
        "在七里滨下车，等一盏灯亮起：海边小镇的傍晚，直到风停住，在日落之前赶到海边小镇", // 39
    )

    val titleLengthTiers = listOf(24, 39, 45, 59, 64)

    val authors = listOf(
        "岛屿与山海编辑部", // 8
        "林屿",
        "晚风与远山记录者", // 8
        "陈小满",
        "北纬三十度摄影组", // 8
        "南方岛屿来信编辑部", // 9
        "海岸线慢行记录者联盟", // 10
        "阿岳",
        "山野来信",
    )

    private val categoryNames = listOf(
        "城市漫游",       // 4
        "山海徒步",       // 4
        "胶片摄影",       // 4
        "人文与地理",     // 5
        "海岸骑行路线",   // 6
        "古建筑与村落",   // 6
    )

    private val labels = listOf(
        "12 分钟前", "28 分钟前", "46 分钟前", "1 小时前", "2 小时前", "3 小时前",
        "4 小时前", "5 小时前", "6 小时前", "昨天", "今天", "3 天前",
    )

    private val hotIndices = setOf(0, 2, 3, 6, 8, 10) + 11 // 7/12 ≈ 58.3%（11 号边界样本也带 HOT 验证徽标与空 meta 共存）
    val readIds: Set<String> = setOf("p1", "p4", "p7")

    fun categories(): List<String> = listOf("全部") + categoryNames

    fun feedItems(covers: List<String>): List<PostSummary> = titles.mapIndexed { index, title ->
        val boundary = index == titles.lastIndex
        PostSummary(
            id = "p$index",
            url = "/archives/$index/",
            title = title,
            author = if (boundary) null else authors[index % authors.size],
            publishedAt = null,
            publishedLabel = labels[index % labels.size],
            categories = if (boundary) emptyList() else listOf(categoryNames[index % categoryNames.size]),
            coverUrl = if (boundary) null else covers[index % covers.size],
            hot = index in hotIndices,
        )
    }

    fun feedUiState(covers: List<String>, mode: FeedCardMode): FeedUiState = FeedUiState(
        items = feedItems(covers),
        categories = categoryNames.map { Category(it, it) },
        selectedCategorySlug = null,
        cardMode = mode,
        isInitialLoading = false,
        hasNextPage = true,
        readPostIds = readIds,
    )

    fun detailUiState(
        covers: List<String>,
        commentsOpen: Boolean,
        withVideo: Boolean = false,
        title: String = titles[0],
    ): DetailUiState {
        val blocks = buildList<PostBlock> {
            add(PostBlock.Text("b1", "从镰仓到藤泽，十公里的铁轨有一半藏在小巷里。拐过腰越的路口，海就到了眼前。", "p"))
            add(PostBlock.Image("m1", "img-1", covers[covers.size - 1], "镰仓高校前，等一列电车经过。"))
            add(PostBlock.Text("b2", "道口的铃响了，站台上只剩我一个人。隔着公路，海浪声和电车声交叠在一起。等最后一节车厢驶过，路对面的海面重新连成一片。", "p"))
            if (withVideo) add(PostBlock.Video("v1", "video-1", sources = emptyList()))
            add(PostBlock.Text("b3", "沿着海岸线再往西，路灯还没有亮。沙滩上留下两行脚印，很快被潮水抹平。", "p"))
            add(PostBlock.Image("m2", "img-2", covers[2 % covers.size], "傍晚的江之电，车厢里亮起灯。"))
            add(PostBlock.Text("b4", "回程的车厢里有人抱着冲浪板睡着，广播报站的声音被海风盖过去一半。", "p"))
        }
        val authorName = authors[0]
        val detail = PostDetail(
            id = "8316",
            title = title,
            author = authorName,
            authorId = "12",
            publishedAt = null,
            publishedLabel = "12 分钟前",
            categories = listOf(Category("city-walk", categoryNames[0]), Category("film", categoryNames[2])),
            tags = listOf(
                PostLink("江之电", "https://example.com/tag/enoden/"),
                PostLink("镰仓散步", "https://example.com/tag/kamakura/"),
                PostLink("海岸线慢行", "https://example.com/tag/coastal-walk/"),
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
                count = 486,
                topLevel = 86,
                items = listOf(
                    PostComment(
                        id = "c1", parentId = "", text = "去年也坐过这一段，刚出小巷，车厢里的人都转头看海了。那一分钟全车安静得只剩轨道声。",
                        createdAt = null, createdLabel = "9 分钟前", author = "周日来信", avatarUrl = null,
                        isTop = false, isSystem = false, isOfficial = false, isGod = true, children = emptyList(),
                    ),
                    PostComment(
                        id = "c2", parentId = "", text = "想知道第一段视频是几点拍的？光照到车窗上的颜色好漂亮，像加了一层暖色滤镜。",
                        createdAt = null, createdLabel = "8 分钟前", author = "木木", avatarUrl = null,
                        isTop = false, isSystem = false, isOfficial = false, isGod = false,
                        children = listOf(
                            PostComment(
                                id = "c2-1", parentId = "c2", text = "我是上个月去的，下午四点左右光线最好，靠右窗位置更出片。",
                                createdAt = null, createdLabel = "7 分钟前", author = authorName, avatarUrl = null,
                                isTop = false, isSystem = false, isOfficial = false, isGod = false, children = emptyList(),
                            ),
                            PostComment(
                                id = "c2-2", parentId = "c2", text = "同感觉，冬天的金色时刻会再晚半小时，五点半前后车窗都是橘色的。",
                                createdAt = null, createdLabel = "6 分钟前", author = "旅人乙", avatarUrl = null,
                                isTop = false, isSystem = false, isOfficial = false, isGod = false, children = emptyList(),
                            ),
                        ),
                    ),
                    PostComment(
                        id = "c3", parentId = "", text = "喜欢道口那张照片，连等车的时间都变慢了，已经把这篇存进离线库周末带去看。",
                        createdAt = null, createdLabel = "6 分钟前", author = "远山", avatarUrl = null,
                        isTop = true, isSystem = false, isOfficial = false, isGod = false, children = emptyList(),
                    ),
                    PostComment(
                        id = "c4", parentId = "", text = "第二段里浪打过来的声音，戴上耳机听特别清楚。",
                        createdAt = null, createdLabel = "4 分钟前", author = "阿澈", avatarUrl = null,
                        isTop = false, isSystem = false, isOfficial = false, isGod = false, children = emptyList(),
                    ),
                ),
            ),
            commentsOpen = commentsOpen,
            bodyTextSizeSp = 17,
            maxLineWidthDp = 680,
        )
    }

    fun searchUiState(covers: List<String>): SearchUiState = SearchUiState(
        query = "海岸线",
        categories = categoryNames.map { Category(it, it) },
        recentSearches = listOf("海岸线", "城市漫游", "胶片摄影", "古道徒步"),
        results = feedItems(covers),
        isLoading = false,
        hasSearched = true,
        hasNextPage = true,
    )

    private val now = kotlin.time.Clock.System.now().epochSeconds

    fun libraryPosts(covers: List<String>): List<LibraryPost> = titles.take(7).mapIndexed { index, title ->
        LibraryPost(
            postId = "l$index",
            title = title,
            author = authors[index % authors.size],
            coverUrl = covers[index % covers.size],
            categories = listOf(categoryNames[index % categoryNames.size]),
            favoriteAt = kotlin.time.Instant.fromEpochSeconds(now),
            watchLaterAt = null,
            lastOpenedAt = kotlin.time.Instant.fromEpochSeconds(now - index * 3600L),
            updatedAt = kotlin.time.Instant.fromEpochSeconds(now - index * 3600L),
        )
    }

    fun profileUiState(covers: List<String>): ProfileUiState {
        val library = libraryPosts(covers)
        return ProfileUiState(
            favorites = library.take(3),
            watchLater = library.take(3),
            history = library,
            selectedShelf = ProfileShelf.HISTORY,
        )
    }

    fun archives(): List<OfflineArchive> = listOf(
        Triple(titles[2], 186L, "今天"),
        Triple(titles[5], 23L, "昨天"),
        Triple(titles[10], 92L, "昨天"),
        Triple(titles[7], 16L, "昨天"),
    ).mapIndexed { index, (title, mb, _) ->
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
            tags = listOf("山海徒步"),
            bodyText = "摄影师阿澈带着一台防水相机游进浪区，等一个只有半秒钟的瞬间。",
            archivedAt = kotlin.time.Instant.fromEpochSeconds(now - index * 86_400L),
            updatedAt = kotlin.time.Instant.fromEpochSeconds(now - index * 86_400L),
        )
    }

    fun downloadUiState(): DownloadUiState {
        val archives = archives()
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
        return DownloadUiState(
            archives = archives,
            images = images,
            videos = listOf(images.first().copy(mediaId = "clip", kind = ArchiveAssetKind.VIDEO_MP4)),
            downloadedCount = archives.size,
            totalDownloadedBytes = archives.sumOf { it.totalBytes },
        )
    }
}

internal object DesignSceneSupport {
    fun wide(width: Int, fontScale: Float = 1f) = WindowLayout(
        widthBucket = when {
            width >= 1280 -> WidthBucket.LARGE
            width >= 840 -> WidthBucket.EXPANDED
            width >= 600 -> WidthBucket.MEDIUM
            else -> WidthBucket.COMPACT
        },
        widthDp = width,
        fontScale = fontScale,
    )

    fun compact(width: Int, fontScale: Float = 1f) =
        WindowLayout(WidthBucket.COMPACT, width, fontScale)

    fun serveCovers(node: LocalNode): List<String> {
        val inputDir = Path.of("build", "design-shots", "input")
        LandscapeFixtureImages.writeGeneratedSamples(Path.of("build", "design-shots", "generated-covers"))
        return (0 until 10).map { index ->
            val file = inputDir.resolve("$index.jpg")
            val bytes = if (Files.isRegularFile(file)) {
                Files.readAllBytes(file)
            } else {
                LandscapeFixtureImages.jpegBytes(index)
            }
            node.content["/cover-$index.jpg"] = bytes
            "${node.origin}/cover-$index.jpg"
        }
    }

    @Composable
    fun theme(theme: MatrixTheme, content: @Composable () -> Unit) {
        AppTheme(themeMode = theme.mode, amoledBlack = theme.amoled, dynamicColor = false, accent = theme.accent, content = content)
    }

    @Composable
    fun shell(
        width: Int,
        fontScale: Float = 1f,
        destination: TopDestination = TopDestination.FEED,
        primary: Boolean = true,
        content: @Composable () -> Unit,
    ) {
        AdaptiveNavShell(
            layout = wide(width, fontScale),
            currentDestination = destination,
            showPrimaryNavigation = primary,
            floatingNavBar = false,
            downloadBadgeCount = 2,
            onSelectDestination = {},
        ) { _ ->
            Box(Modifier.fillMaxSize()) { content() }
        }
    }

    @Composable
    fun feedScreen(
        width: Int,
        fontScale: Float,
        mode: FeedCardMode,
        loader: ArticleImageLoader,
        covers: List<String>,
    ) {
        val layout = wide(width, fontScale)
        FeedScreen(
            state = DesignFixtureData.feedUiState(covers, mode),
            layout = layout.toFeedLayout(mode, hasSideDetailOpen = false),
            selectedPostId = null,
            imageLoader = loader,
            snackbarHostState = remember { SnackbarHostState() },
            onAction = {},
        )
    }

    @Composable
    fun splitScreen(
        width: Int,
        fontScale: Float,
        loader: ArticleImageLoader,
        covers: List<String>,
        comments: Boolean,
        cardMode: FeedCardMode = FeedCardMode.LARGE,
    ) {
        val layout = wide(width, fontScale)
        val paneWidth = layout.splitFor(cardMode).paneWidthDp
        AdaptiveNavShell(
            layout = layout,
            currentDestination = TopDestination.FEED,
            showPrimaryNavigation = true,
            floatingNavBar = false,
            downloadBadgeCount = 2,
            onSelectDestination = {},
        ) { _ ->
            if (comments) {
                Box(Modifier.fillMaxSize()) {
                    DetailScreen(
                        listState = rememberLazyListState(),
                        state = DesignFixtureData.detailUiState(covers, commentsOpen = true),
                        windowLayout = layout,
                        imageLoader = loader,
                        snackbarHostState = remember { SnackbarHostState() },
                        selectVideoUrl = { "" },
                        onAction = {},
                    )
                }
            } else {
                Row(Modifier.fillMaxSize()) {
                    Box(Modifier.width(paneWidth.dp).fillMaxHeight()) {
                        FeedScreen(
                            state = DesignFixtureData.feedUiState(covers, cardMode),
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
                            state = DesignFixtureData.detailUiState(covers, commentsOpen = false),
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

    @Composable
    fun downloadScreen(loader: ArticleImageLoader, covers: List<String>) {
        val state = DesignFixtureData.downloadUiState()
        DownloadScreen(
            state = state,
            snackbarHostState = remember { SnackbarHostState() },
            onAction = {},
            availableBytes = 42_600_000_000L,
            thumbnail = { path ->
                val images = state.images
                val index = images.indexOfFirst { it.relativePath == path }.coerceAtLeast(0)
                val cover = covers[listOf(2, 1, 7, 4)[index % 4] % covers.size]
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

    @Composable
    fun profileScreen(loader: ArticleImageLoader, covers: List<String>) {
        ProfileScreen(
            state = DesignFixtureData.profileUiState(covers),
            downloadCount = 4,
            imageLoader = loader,
            onAction = {},
            isDarkTheme = false,
        )
    }

    @Composable
    fun searchScreen(width: Int, fontScale: Float, loader: ArticleImageLoader, covers: List<String>) {
        SearchScreen(
            state = DesignFixtureData.searchUiState(covers),
            windowLayout = wide(width, fontScale),
            imageLoader = loader,
            snackbarHostState = remember { SnackbarHostState() },
            onAction = {},
        )
    }

    fun appearanceState() = SettingsUiState(
        preferences = AppPreferences(dynamicColor = false),
        selectedSection = com.app.mrds.feature.settings.navigation.SettingsSection.APPEARANCE,
    )
}
