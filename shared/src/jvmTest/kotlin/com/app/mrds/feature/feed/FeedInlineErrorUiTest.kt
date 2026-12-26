package com.app.mrds.feature.feed

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import coil3.PlatformContext
import com.app.mrds.core.SemanticsQuery
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.Category
import com.app.mrds.core.model.FeedCardMode
import com.app.mrds.core.model.PostSummary
import com.app.mrds.core.ui.adaptive.WidthBucket
import com.app.mrds.core.ui.adaptive.WindowLayout
import com.app.mrds.core.ui.theme.AppTheme
import com.app.mrds.feature.feed.presentation.FeedScreen
import com.app.mrds.feature.feed.presentation.FeedUiAction
import com.app.mrds.feature.feed.presentation.FeedUiState
import com.app.mrds.feature.feed.presentation.toFeedLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class FeedInlineErrorUiTest {
    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun paginationFooterShowsInlineRetryAndWideHeaderShowsRefresh() = runBlocking {
        val loader = ArticleImageLoader(PlatformContext.INSTANCE)
        try {
            withContext(Dispatchers.Main) {
                val actions = mutableListOf<FeedUiAction>()
                val post = PostSummary(
                    id = "p1",
                    url = "/archives/p1/",
                    title = "测试文章",
                    author = "作者",
                    publishedAt = null,
                    publishedLabel = "今天",
                    categories = listOf("旅行"),
                    coverUrl = null,
                    hot = false,
                )
                val layout = WindowLayout(WidthBucket.LARGE).toFeedLayout(FeedCardMode.COMPACT)
                val state = FeedUiState(
                    items = listOf(post),
                    categories = listOf(Category("city", "城市漫游")),
                    isInitialLoading = false,
                    hasNextPage = true,
                    loadMoreErrorMessage = "网络连接失败，请稍后重试",
                )
                val scene = ImageComposeScene(1360, 888, coroutineContext = Dispatchers.Main) {
                    AppTheme(dynamicColor = false) {
                        FeedScreen(
                            state = state,
                            layout = layout,
                            selectedPostId = null,
                            imageLoader = loader,
                            snackbarHostState = remember { SnackbarHostState() },
                            onAction = { actions += it },
                        )
                    }
                }
                try {
                    var nanos = 0L
                    repeat(10) {
                        nanos += 100_000_000L
                        scene.render(nanos).close()
                        delay(40)
                    }
                    val root = scene.semanticsOwners.first().rootSemanticsNode
                    assertNotNull(SemanticsQuery.findByText(root, "网络连接失败，请稍后重试"))
                    val retry = assertNotNull(SemanticsQuery.findByText(root, "重试加载"))
                    assertTrue(SemanticsQuery.click(retry))
                    assertTrue(FeedUiAction.LoadNextPage in actions)
                    assertTrue(FeedUiAction.Refresh !in actions)

                    actions.clear()
                    val refresh = assertNotNull(SemanticsQuery.findByDesc(root, "刷新"))
                    assertTrue(SemanticsQuery.click(refresh))
                    assertTrue(FeedUiAction.Refresh in actions)

                    actions.clear()
                    val switch = assertNotNull(SemanticsQuery.findByDesc(root, "切换到大图卡片"))
                    assertTrue(SemanticsQuery.click(switch))
                    assertTrue(actions.single() == FeedUiAction.ToggleCardMode)

                    actions.clear()
                    val chip = assertNotNull(SemanticsQuery.findByText(root, "城市漫游"))
                    assertTrue(SemanticsQuery.click(chip))
                    assertTrue(actions.single() == FeedUiAction.SelectCategory("city"))
                } finally {
                    scene.close()
                }
            }
        } finally {
            loader.close()
        }
    }
}
