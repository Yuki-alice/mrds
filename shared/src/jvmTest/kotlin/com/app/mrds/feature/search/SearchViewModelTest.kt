package com.app.mrds.feature.search

import com.app.mrds.core.domain.ContentRepository
import com.app.mrds.core.domain.PreferencesRepository
import com.app.mrds.core.model.AppPreferences
import com.app.mrds.core.model.ArchiveIndexPage
import com.app.mrds.core.model.Category
import com.app.mrds.core.model.CommentList
import com.app.mrds.core.model.Pagination
import com.app.mrds.core.model.PostDetail
import com.app.mrds.core.model.PostPage
import com.app.mrds.core.model.PostSummary
import com.app.mrds.feature.search.presentation.SearchUiAction
import com.app.mrds.feature.search.presentation.SearchViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {
    private val testScheduler = TestCoroutineScheduler()
    private val testDispatcher = StandardTestDispatcher(testScheduler)

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun combinedKeywordAndCategoryAutoFetchesUntilFirstMatchingPage() = runTest(testScheduler) {
        val repo = SearchContentFake().apply {
            searchResponder = { _, page ->
                if (page < 4) {
                    pageOf(listOf(post("other-$page", listOf("美食"))), page, next = true)
                } else {
                    pageOf(
                        listOf(post("match-1", listOf("旅行")), post("other-4", listOf("美食"))),
                        page = 4,
                        next = true,
                    )
                }
            }
        }
        val vm = SearchViewModel(repo, SearchPrefsFake())
        advanceUntilIdle()

        vm.onAction(SearchUiAction.QueryChanged("海岸"))
        vm.onAction(SearchUiAction.SelectCategory("travel"))
        advanceUntilIdle()

        assertEquals(listOf(1, 2, 3, 4), repo.searchPages)
        assertEquals(listOf("match-1"), vm.state.value.results.map { it.id })
        assertEquals(4, vm.state.value.currentPage)
        assertTrue(vm.state.value.hasNextPage, "Stopping on a match must keep remaining pages available")
        assertFalse(vm.state.value.isLoading)
        assertTrue(vm.state.value.errorMessage == null)
    }

    @Test
    fun combinedSearchStopsAtEightPagesAndPreservesHasNextPage() = runTest(testScheduler) {
        val repo = SearchContentFake().apply {
            searchResponder = { _, page ->
                pageOf(listOf(post("other-$page", listOf("美食"))), page, next = true)
            }
        }
        val vm = SearchViewModel(repo, SearchPrefsFake())
        advanceUntilIdle()

        vm.onAction(SearchUiAction.QueryChanged("海岸"))
        vm.onAction(SearchUiAction.SelectCategory("travel"))
        advanceUntilIdle()

        assertEquals((1..8).toList(), repo.searchPages)
        assertTrue(vm.state.value.results.isEmpty())
        assertEquals(8, vm.state.value.currentPage)
        assertTrue(vm.state.value.hasNextPage)
        assertFalse(vm.state.value.isLoading)
    }

    @Test
    fun loadNextPageContinuesAcrossEmptyFilteredPagesAndDeduplicatesNewMatches() = runTest(testScheduler) {
        val repo = SearchContentFake().apply {
            searchResponder = { _, page ->
                when (page) {
                    1 -> pageOf(listOf(post("m1", listOf("旅行"))), page = 1, next = true)
                    2 -> pageOf(
                        listOf(post("m1", listOf("旅行")), post("other-2", listOf("美食"))),
                        page = 2,
                        next = true,
                    )
                    in 3..5 -> pageOf(listOf(post("other-$page", listOf("美食"))), page, next = true)
                    else -> pageOf(listOf(post("m2", listOf("旅行"))), page, next = true)
                }
            }
        }
        val vm = SearchViewModel(repo, SearchPrefsFake())
        advanceUntilIdle()
        vm.onAction(SearchUiAction.QueryChanged("海岸"))
        vm.onAction(SearchUiAction.SelectCategory("travel"))
        advanceUntilIdle()
        assertEquals(listOf("m1"), vm.state.value.results.map { it.id })

        repo.searchPages.clear()
        vm.onAction(SearchUiAction.LoadNextPage)
        advanceUntilIdle()

        assertEquals(listOf(2, 3, 4, 5, 6), repo.searchPages)
        assertEquals(listOf("m1", "m2"), vm.state.value.results.map { it.id })
        assertEquals(6, vm.state.value.currentPage)
        assertTrue(vm.state.value.hasNextPage)
        assertFalse(vm.state.value.isLoadingMore)
    }

    @Test
    fun loadNextPageStopsAfterFiveNonMatchingPagesWithHasNextPageTrue() = runTest(testScheduler) {
        val repo = SearchContentFake().apply {
            searchResponder = { _, page ->
                if (page == 1) {
                    pageOf(listOf(post("m1", listOf("旅行"))), page = 1, next = true)
                } else {
                    pageOf(listOf(post("other-$page", listOf("美食"))), page, next = true)
                }
            }
        }
        val vm = SearchViewModel(repo, SearchPrefsFake())
        advanceUntilIdle()
        vm.onAction(SearchUiAction.QueryChanged("海岸"))
        vm.onAction(SearchUiAction.SelectCategory("travel"))
        advanceUntilIdle()

        repo.searchPages.clear()
        vm.onAction(SearchUiAction.LoadNextPage)
        advanceUntilIdle()

        assertEquals(listOf(2, 3, 4, 5, 6), repo.searchPages)
        assertEquals(listOf("m1"), vm.state.value.results.map { it.id })
        assertEquals(6, vm.state.value.currentPage)
        assertTrue(vm.state.value.hasNextPage)
        assertFalse(vm.state.value.isLoadingMore)
    }

    @Test
    fun newerSearchTokenRejectsLateNonCancellableResultFromPreviousQuery() = runTest(testScheduler) {
        val firstGate = CompletableDeferred<Unit>()
        val repo = SearchContentFake().apply {
            searchResponder = { query, page ->
                if (query == "first") {
                    withContext(NonCancellable) { firstGate.await() }
                    pageOf(listOf(post("old-result", listOf("旅行"))), page = 1, next = false)
                } else {
                    pageOf(listOf(post("new-result", listOf("旅行"))), page = 1, next = false)
                }
            }
        }
        val vm = SearchViewModel(repo, SearchPrefsFake())
        advanceUntilIdle()

        vm.onAction(SearchUiAction.QueryChanged("first"))
        vm.onAction(SearchUiAction.SubmitSearch)
        advanceUntilIdle()
        assertTrue(vm.state.value.isLoading)

        vm.onAction(SearchUiAction.QueryChanged("second"))
        vm.onAction(SearchUiAction.SubmitSearch)
        advanceUntilIdle()
        assertEquals(listOf("new-result"), vm.state.value.results.map { it.id })

        firstGate.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf("new-result"), vm.state.value.results.map { it.id })
        assertFalse(vm.state.value.isLoading)
    }

    private class SearchContentFake : ContentRepository {
        var searchResponder: suspend (String, Int) -> PostPage = { _, page ->
            pageOf(listOf(post("default", listOf("旅行"))), page, next = false)
        }
        val searchPages = mutableListOf<Int>()

        override suspend fun searchPosts(query: String, page: Int, forceRefresh: Boolean): PostPage {
            searchPages.add(page)
            return searchResponder(query, page)
        }

        override suspend fun getCategories(): List<Category> = listOf(
            Category("travel", "旅行"),
            Category("food", "美食"),
        )

        override suspend fun getCategoryPage(slug: String, page: Int, forceRefresh: Boolean): PostPage =
            pageOf(listOf(post("cat-$slug-$page", listOf(slug))), page, next = false)

        override suspend fun getHomePage(page: Int, forceRefresh: Boolean): PostPage = error("Unused")
        override suspend fun getTagPage(slug: String, page: Int, forceRefresh: Boolean): PostPage = error("Unused")
        override suspend fun getAuthorPage(authorId: String, page: Int, forceRefresh: Boolean): PostPage = error("Unused")
        override suspend fun getArchiveIndexPage(page: Int, forceRefresh: Boolean): ArchiveIndexPage = error("Unused")
        override suspend fun getPostDetail(postId: String, forceRefresh: Boolean): PostDetail = error("Unused")
        override suspend fun getPostComments(postId: String, forceRefresh: Boolean): CommentList = error("Unused")
        override fun getIndexedPostStream(postId: String): Flow<PostSummary?> = flowOf(null)
    }

    private class SearchPrefsFake : PreferencesRepository {
        private val flow = MutableStateFlow(AppPreferences())
        override fun getPreferencesStream(): Flow<AppPreferences> = flow
        override suspend fun getPreferences(): AppPreferences = flow.value
        override suspend fun updatePreferences(transform: (AppPreferences) -> AppPreferences) {
            flow.value = transform(flow.value)
        }
        override suspend fun addRecentSearch(query: String) = Unit
        override suspend fun removeRecentSearch(query: String) = Unit
        override suspend fun clearRecentSearches() = Unit
    }
}

private fun pageOf(items: List<PostSummary>, page: Int, next: Boolean) = PostPage(
    items = items,
    pagination = Pagination(current = page, total = 20, nextUrl = if (next) "/page/${page + 1}/" else null),
)

private fun post(id: String, categories: List<String>) = PostSummary(
    id = id,
    url = "/archives/$id/",
    title = "标题-$id",
    author = "作者",
    publishedAt = null,
    publishedLabel = "今天",
    categories = categories,
    coverUrl = null,
    hot = false,
)

