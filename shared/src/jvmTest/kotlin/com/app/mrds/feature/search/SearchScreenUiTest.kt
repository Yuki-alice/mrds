package com.app.mrds.feature.search

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import coil3.PlatformContext
import com.app.mrds.core.SemanticsQuery
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.ui.adaptive.WidthBucket
import com.app.mrds.core.ui.adaptive.WindowLayout
import com.app.mrds.core.ui.theme.AppTheme
import com.app.mrds.feature.search.presentation.SearchScreen
import com.app.mrds.feature.search.presentation.SearchUiAction
import com.app.mrds.feature.search.presentation.SearchUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SearchScreenUiTest {
    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun emptyFilteredFirstBatchOffersContinueLoadAndVisibleSubmitButton() = runBlocking {
        val loader = ArticleImageLoader(PlatformContext.INSTANCE)
        try {
            withContext(Dispatchers.Main) {
                val actions = mutableListOf<SearchUiAction>()
                val state = SearchUiState(
                    query = "海岸",
                    hasSearched = true,
                    results = emptyList(),
                    isLoading = false,
                    hasNextPage = true,
                    isLoadingMore = false,
                )
                val scene = ImageComposeScene(400, 872, coroutineContext = Dispatchers.Main) {
                    AppTheme(dynamicColor = false) {
                        SearchScreen(
                            state = state,
                            windowLayout = WindowLayout(WidthBucket.COMPACT, 400),
                            imageLoader = loader,
                            snackbarHostState = remember { SnackbarHostState() },
                            onAction = { actions += it },
                        )
                    }
                }
                try {
                    var nanos = 0L
                    repeat(12) {
                        nanos += 100_000_000L
                        scene.render(nanos).close()
                        delay(40)
                    }
                    val root = scene.semanticsOwners.first().rootSemanticsNode
                    assertNotNull(SemanticsQuery.findByText(root, "当前已加载页暂无匹配"))
                    assertNull(SemanticsQuery.findByText(root, "没有找到匹配内容"))
                    val more = assertNotNull(SemanticsQuery.findByText(root, "继续加载"))
                    assertTrue(SemanticsQuery.click(more))
                    assertTrue(SearchUiAction.LoadNextPage in actions)

                    val submit = descendants(root).firstOrNull { node ->
                        val texts = if (SemanticsProperties.Text in node.config) {
                            node.config[SemanticsProperties.Text].map { it.text }
                        } else {
                            emptyList()
                        }
                        "搜索" in texts && SemanticsActions.OnClick in node.config
                    }
                    assertNotNull(submit)
                    assertTrue(SemanticsQuery.click(submit))
                    assertTrue(SearchUiAction.SubmitSearch in actions)
                } finally {
                    scene.close()
                }
            }
        } finally {
            loader.close()
        }
    }

    private fun descendants(node: SemanticsNode): List<SemanticsNode> =
        listOf(node) + node.children.flatMap(::descendants)
}
