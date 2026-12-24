package com.app.mrds.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.ui.NavDisplay
import com.app.mrds.core.ui.adaptive.DetailSplitMode
import com.app.mrds.core.ui.adaptive.TopDestination
import com.app.mrds.core.ui.theme.AppTheme
import com.app.mrds.feature.detail.navigation.PostDetailRoute
import com.app.mrds.feature.feed.navigation.FeedRoute
import com.app.mrds.feature.search.navigation.SearchRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class)
class DetailChainSceneRetentionTest {
    private class Page : ViewModel()

    @Test
    fun pushingAndPoppingLinkedDetailInSplitKeepsFeedAndDetailViewModels() = runBlocking {
        withContext(Dispatchers.Main) {
            val owner = object : ViewModelStoreOwner {
                override val viewModelStore = ViewModelStore()
            }
            val stack = mutableStateListOf<NavKey>(FeedRoute, PostDetailRoute("A"))
            val createdIds = mutableListOf<String>()
            lateinit var feedGrid: androidx.compose.foundation.lazy.grid.LazyGridState
            val scene = ImageComposeScene(1200, 800, coroutineContext = Dispatchers.Main) {
                CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
                    AppTheme(dynamicColor = false) {
                        val entries = rememberTabEntries(TopDestination.FEED, stack) { key ->
                            NavEntry(key) {
                                if (key is FeedRoute) {
                                    feedGrid = rememberLazyGridState()
                                    LazyVerticalGrid(GridCells.Fixed(2), state = feedGrid, modifier = Modifier.fillMaxSize()) {
                                        items(100) { Box(Modifier.height(48.dp)) }
                                    }
                                } else if (key is PostDetailRoute) {
                                    viewModel<Page>(key = "page-${key.postId}") { createdIds += key.postId; Page() }
                                    Box(Modifier.fillMaxSize())
                                }
                            }
                        }
                        val split = shouldShowFeedDetailSplit(TopDestination.FEED, stack, DetailSplitMode.DUO, false, false)
                        NavDisplay(
                            entries = entries,
                            sceneStrategies = if (split) listOf(FeedDetailStrategy(entries.last().contentKey, DetailSplitMode.DUO)) else emptyList(),
                            onBack = { if (stack.size > 1) stack.removeAt(stack.lastIndex) },
                        )
                    }
                }
            }
            var nanos = System.nanoTime()
            suspend fun render() {
                repeat(6) {
                    nanos += 250_000_000L
                    scene.render(nanos).close()
                    delay(20)
                }
            }
            try {
                render()
                feedGrid.scrollToItem(15, 7)
                render()

                // Push linked detail B while in split: stack size becomes 3 and split must stay active.
                stack.add(PostDetailRoute("B"))
                render()
                assertEquals(listOf("A", "B"), createdIds)

                // Push C then pop C and B via back stack removal.
                stack.add(PostDetailRoute("C"))
                render()
                assertEquals(listOf("A", "B", "C"), createdIds)
                stack.removeAt(stack.lastIndex)
                render()
                stack.removeAt(stack.lastIndex)
                render()
                assertEquals(PostDetailRoute("A"), stack.last())
                assertEquals(listOf("A", "B", "C"), createdIds, "Detail A ViewModel was recreated after popping back")
                assertTrue(feedGrid.firstVisibleItemIndex in 13..16, "Feed scroll reset to ${feedGrid.firstVisibleItemIndex}")

                stack.removeAt(stack.lastIndex)
                render()
                assertEquals(listOf<NavKey>(FeedRoute), stack)
                assertTrue(feedGrid.firstVisibleItemIndex > 10, "Feed scroll position was reset")
            } finally {
                scene.close()
                owner.viewModelStore.clear()
            }
        }
    }

    @Test
    fun searchDetailChainStaysFullPageAndKeepsSearchEntryWhenPoppingBack() = runBlocking {
        withContext(Dispatchers.Main) {
            val owner = object : ViewModelStoreOwner {
                override val viewModelStore = ViewModelStore()
            }
            val searchKey = SearchRoute("海岸")
            val stack = mutableStateListOf<NavKey>(FeedRoute, searchKey, PostDetailRoute("A"))
            val createdTags = mutableListOf<String>()
            var renderedTag = ""
            val scene = ImageComposeScene(1360, 888, coroutineContext = Dispatchers.Main) {
                CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
                    AppTheme(dynamicColor = false) {
                        val entries = rememberTabEntries(TopDestination.FEED, stack) { key ->
                            NavEntry(key) {
                                val tag = when (key) {
                                    is FeedRoute -> "feed"
                                    is SearchRoute -> "search"
                                    is PostDetailRoute -> "detail"
                                    else -> "other"
                                }
                                viewModel<Page>(key = "page-$tag-$key") { createdTags += tag; Page() }
                                renderedTag = tag
                                Box(Modifier.fillMaxSize())
                            }
                        }
                        val split = shouldShowFeedDetailSplit(
                            TopDestination.FEED,
                            stack,
                            DetailSplitMode.DUO,
                            immersiveFullscreen = false,
                            commentsOpen = false,
                        )
                        NavDisplay(
                            entries = entries,
                            sceneStrategies = if (split) {
                                listOf(FeedDetailStrategy(entries.last().contentKey, DetailSplitMode.DUO))
                            } else {
                                emptyList()
                            },
                            onBack = { if (stack.size > 1) stack.removeAt(stack.lastIndex) },
                        )
                    }
                }
            }
            var nanos = 0L
            suspend fun render() {
                repeat(6) {
                    nanos += 200_000_000L
                    scene.render(nanos).close()
                    delay(20)
                }
            }
            try {
                render()
                assertEquals("detail", renderedTag)
                assertEquals(listOf("detail"), createdTags.distinct())
                assertTrue("feed" !in createdTags, "Search-detail chain must not mount the home Feed pane")

                stack.removeAt(stack.lastIndex)
                render()
                assertEquals("search", renderedTag)
                assertEquals(1, createdTags.count { it == "search" })
            } finally {
                scene.close()
                owner.viewModelStore.clear()
            }
        }
    }
}
