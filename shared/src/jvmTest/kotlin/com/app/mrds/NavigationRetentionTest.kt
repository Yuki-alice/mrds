package com.app.mrds

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import com.app.mrds.core.ui.adaptive.DetailSplitMode
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.ui.NavDisplay
import coil3.PlatformContext
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.CommentList
import com.app.mrds.core.model.PostBlock
import com.app.mrds.core.model.PostDetail
import com.app.mrds.core.ui.adaptive.AdaptiveNavShell
import com.app.mrds.core.ui.adaptive.TopDestination
import com.app.mrds.core.ui.adaptive.WidthBucket
import com.app.mrds.core.ui.adaptive.WindowLayout
import com.app.mrds.core.ui.theme.AppTheme
import com.app.mrds.feature.detail.navigation.PostDetailRoute
import com.app.mrds.feature.detail.presentation.DetailScreen
import com.app.mrds.feature.detail.presentation.DetailUiState
import com.app.mrds.feature.download.navigation.DownloadRoute
import com.app.mrds.feature.feed.FakeFeedContentRepository
import com.app.mrds.feature.feed.FakeFeedDownloadRepository
import com.app.mrds.feature.feed.FakeNetworkDiagnosticsRepository
import com.app.mrds.feature.feed.FakePreferencesRepository
import com.app.mrds.feature.feed.navigation.FeedRoute
import com.app.mrds.feature.feed.presentation.FeedViewModel
import com.app.mrds.feature.profile.navigation.ProfileRoute
import com.app.mrds.navigation.FeedDetailStrategy
import com.app.mrds.navigation.rememberTabEntries
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalComposeUiApi::class)
class NavigationRetentionTest {
    private class Page : ViewModel()

    @Test
    fun decoratedTabsAndSplitKeepStoresAndScroll(): Unit = runBlocking {
        withContext(Dispatchers.Main) {
            val owner = object : ViewModelStoreOwner {
                override val viewModelStore = ViewModelStore()
            }
            var tab by mutableStateOf(TopDestination.FEED)
            var wide by mutableStateOf(false)
            var mode by mutableStateOf(DetailSplitMode.COLUMN)
            var measuredListWidth = 0
            val feed = mutableStateListOf<NavKey>(FeedRoute)
            val stacks = mapOf(
                TopDestination.FEED to feed,
                TopDestination.DOWNLOAD to listOf(DownloadRoute),
                TopDestination.PROFILE to listOf(ProfileRoute),
            )
            val repository = FakeFeedContentRepository()
            val created = mutableListOf<NavKey>()
            lateinit var grid: LazyGridState
            val scene = ImageComposeScene(900, 480, coroutineContext = Dispatchers.Main) {
                CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
                    val entries = stacks.mapValues { (destination, keys) ->
                        rememberTabEntries(destination, keys) { key ->
                            NavEntry(key) {
                                if (key == FeedRoute) {
                                    viewModel<FeedViewModel> {
                                        created += key
                                        FeedViewModel(
                                            repository, FakePreferencesRepository(),
                                            FakeNetworkDiagnosticsRepository(), FakeFeedDownloadRepository(),
                                        )
                                    }
                                    grid = rememberLazyGridState()
                                    LazyVerticalGrid(
                                        GridCells.Fixed(if (wide) 2 else 1),
                                        modifier = Modifier.fillMaxSize().onSizeChanged { measuredListWidth = it.width },
                                        state = grid,
                                    ) {
                                        items(100) { Box(Modifier.height(48.dp)) }
                                    }
                                } else {
                                    viewModel<Page> {
                                        created += key
                                        Page()
                                    }
                                    Box(Modifier.fillMaxSize())
                                }
                            }
                        }
                    }.getValue(tab)
                    val split = wide && tab == TopDestination.FEED && feed.size == 2
                    AdaptiveNavShell(
                        layout = WindowLayout(if (wide) WidthBucket.EXPANDED else WidthBucket.COMPACT),
                        currentDestination = tab,
                        showPrimaryNavigation = entries.size == 1 || split,
                        floatingNavBar = false,
                        downloadBadgeCount = 0,
                        onSelectDestination = { tab = it },
                    ) {
                        NavDisplay(
                            entries = entries,
                            sceneStrategies = if (split) listOf(FeedDetailStrategy(entries.last().contentKey, mode)) else emptyList(),
                            onBack = {},
                        )
                    }
                }
            }
            var nanos = System.nanoTime()
            suspend fun render() {
                repeat(5) {
                    nanos += 300_000_000L
                    scene.render(nanos).close()
                    delay(10)
                }
            }
            try {
                render()
                grid.scrollToItem(24, 11)
                render()
                tab = TopDestination.DOWNLOAD
                render()
                tab = TopDestination.PROFILE
                render()
                tab = TopDestination.FEED
                render()
                assertEquals(24, grid.firstVisibleItemIndex)
                assertEquals(11, grid.firstVisibleItemScrollOffset)
                val detail = PostDetailRoute("42")
                feed.add(detail)
                render()
                wide = true
                render()
                assertEquals(374, measuredListWidth)
                mode = DetailSplitMode.DUO
                render()
                assertEquals(584, measuredListWidth)
                mode = DetailSplitMode.COLUMN
                render()
                assertEquals(374, measuredListWidth)
                assertEquals(24, grid.firstVisibleItemIndex)
                tab = TopDestination.DOWNLOAD
                render()
                tab = TopDestination.FEED
                render()
                assertEquals(24, grid.firstVisibleItemIndex)
                wide = false
                render()
                feed.removeAt(1)
                render()
                assertEquals(24, grid.firstVisibleItemIndex)
                assertEquals(11, grid.firstVisibleItemScrollOffset)
                assertEquals(1, repository.homeLoads)
                assertEquals(listOf<NavKey>(FeedRoute, DownloadRoute, ProfileRoute, detail), created)
            } finally {
                scene.close()
                owner.viewModelStore.clear()
            }
        }
    }

    @Test
    fun adaptiveShellSwitchesChromeAcrossBreakpointsWithoutRemountingContent(): Unit = runBlocking {
        withContext(Dispatchers.Main) {
            val owner = object : ViewModelStoreOwner {
                override val viewModelStore = ViewModelStore()
            }
            var bucket by mutableStateOf(WidthBucket.COMPACT)
            var showPrimaryNavigation by mutableStateOf(true)
            var floatingNavBar by mutableStateOf(false)
            val repository = FakeFeedContentRepository()
            var feedViewModelCount = 0
            lateinit var grid: LazyGridState
            val scene = ImageComposeScene(900, 480, coroutineContext = Dispatchers.Main) {
                CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
                    val entries = rememberTabEntries(
                        TopDestination.FEED,
                        listOf<NavKey>(FeedRoute),
                    ) { key ->
                        NavEntry(key) {
                            viewModel<FeedViewModel> {
                                feedViewModelCount++
                                FeedViewModel(
                                    repository, FakePreferencesRepository(),
                                    FakeNetworkDiagnosticsRepository(), FakeFeedDownloadRepository(),
                                )
                            }
                            grid = rememberLazyGridState()
                            LazyVerticalGrid(GridCells.Fixed(if (bucket == WidthBucket.COMPACT) 1 else 2), state = grid) {
                                items(100) { Box(Modifier.height(48.dp)) }
                            }
                        }
                    }
                    AdaptiveNavShell(
                        layout = WindowLayout(bucket),
                        currentDestination = TopDestination.FEED,
                        showPrimaryNavigation = showPrimaryNavigation,
                        floatingNavBar = floatingNavBar,
                        downloadBadgeCount = 0,
                        onSelectDestination = {},
                    ) {
                        NavDisplay(entries = entries, onBack = {})
                    }
                }
            }
            var nanos = System.nanoTime()
            suspend fun render() {
                repeat(4) {
                    nanos += 300_000_000L
                    scene.render(nanos).close()
                    delay(10)
                }
            }
            try {
                render()
                grid.scrollToItem(18, 9)
                render()
                // Mimics Desktop startup resize COMPACT (0dp) -> MEDIUM / EXPANDED (800dp+)
                bucket = WidthBucket.MEDIUM
                render()
                bucket = WidthBucket.EXPANDED
                render()
                // Switch back to COMPACT and toggle floating pill bar & hidden primary nav
                bucket = WidthBucket.COMPACT
                render()
                floatingNavBar = true
                render()
                showPrimaryNavigation = false
                render()
                showPrimaryNavigation = true
                floatingNavBar = false
                render()

                assertEquals(18, grid.firstVisibleItemIndex)
                assertEquals(9, grid.firstVisibleItemScrollOffset)
                assertEquals(1, feedViewModelCount)
                assertEquals(1, repository.homeLoads)
            } finally {
                scene.close()
                owner.viewModelStore.clear()
            }
        }
    }

    @Test
    fun detailScreenRendersOnNarrowAndWideWidthsWithoutConstraintCrash(): Unit = runBlocking {
        withContext(Dispatchers.Main) {
            val imageLoader = ArticleImageLoader(PlatformContext.INSTANCE)
            val detail = PostDetail(
                id = "8316",
                title = "窄屏详情工具栏与响应式约束验证",
                author = "测试作者",
                authorId = "1",
                publishedAt = null,
                publishedLabel = "今天",
                categories = emptyList(),
                tags = emptyList(),
                blocks = listOf(
                    PostBlock.Text("b-1", "正文测试段落", "p"),
                    PostBlock.Video("b-2", "video-1", sources = emptyList()),
                ),
                filteredNodes = 0,
            )
            val state = DetailUiState(
                postId = "8316",
                initialTitle = detail.title,
                detail = detail,
                isLoading = false,
                comments = CommentList(count = 128, topLevel = 12, items = emptyList()),
            )
            try {
                for ((width, bucket) in listOf(
                    320 to WidthBucket.COMPACT,
                    360 to WidthBucket.COMPACT,
                    960 to WidthBucket.EXPANDED,
                )) {
                    val scene = ImageComposeScene(width, 680, coroutineContext = Dispatchers.Main) {
                        AppTheme {
                            val listState = rememberLazyListState()
                            val snackbar = remember { SnackbarHostState() }
                            DetailScreen(
                                listState = listState,
                                state = state,
                                windowLayout = WindowLayout(bucket),
                                imageLoader = imageLoader,
                                snackbarHostState = snackbar,
                                selectVideoUrl = { "" },
                                onAction = {},
                            )
                        }
                    }
                    try {
                        var nanos = System.nanoTime()
                        repeat(3) {
                            nanos += 300_000_000L
                            scene.render(nanos).close()
                            delay(10)
                        }
                    } finally {
                        scene.close()
                    }
                }
            } finally {
                imageLoader.close()
            }
        }
    }
}
