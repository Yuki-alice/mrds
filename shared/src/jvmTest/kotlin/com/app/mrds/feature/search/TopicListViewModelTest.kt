package com.app.mrds.feature.search

import com.app.mrds.core.domain.ContentRepository
import com.app.mrds.core.error.AppError
import com.app.mrds.core.model.ArchiveIndexPage
import com.app.mrds.core.model.Category
import com.app.mrds.core.model.CommentList
import com.app.mrds.core.model.Pagination
import com.app.mrds.core.model.PostDetail
import com.app.mrds.core.model.PostPage
import com.app.mrds.core.model.PostSummary
import com.app.mrds.core.model.TopicKind
import com.app.mrds.feature.search.presentation.TopicListViewModel
import com.app.mrds.feature.search.presentation.TopicUiAction
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class TopicListViewModelTest {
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
    fun selectCategoryDuringLoadingCancelsPriorJobAndUsesCapturedSlug() = runTest(testScheduler) {
        val gateA = CompletableDeferred<Unit>()
        val gateB = CompletableDeferred<Unit>()
        val repo = TopicContentFake().apply {
            responder = { slug, page ->
                when (slug) {
                    "a" -> {
                        withContext(NonCancellable) { gateA.await() }
                        pageOf(listOf(post("stale-a")), page = 1, next = false)
                    }
                    "b" -> {
                        withContext(NonCancellable) { gateB.await() }
                        pageOf(listOf(post("stale-b")), page = 1, next = false)
                    }
                    else -> pageOf(listOf(post("fresh-c-$page")), page = 1, next = false)
                }
            }
        }
        val vm = TopicListViewModel(repo, TopicKind.CATEGORY, "a")
        advanceUntilIdle()
        assertEquals(listOf("a"), repo.requestedSlugs)
        assertTrue(vm.state.value.isLoading)

        vm.onAction(TopicUiAction.SelectCategory("b"))
        assertEquals("b", vm.state.value.selectedSlug)
        assertTrue(vm.state.value.items.isEmpty())
        assertTrue(vm.state.value.isLoading)

        // Switching again while B is still loading must also work.
        vm.onAction(TopicUiAction.SelectCategory("c"))
        runCurrent()
        assertEquals("c", vm.state.value.selectedSlug)
        assertEquals("c", repo.lastStartedSlug)
        advanceUntilIdle()
        assertEquals(listOf("fresh-c-1"), vm.state.value.items.map { it.id })

        gateA.complete(Unit)
        gateB.complete(Unit)
        advanceUntilIdle()

        assertEquals("c", vm.state.value.selectedSlug)
        assertEquals(listOf("fresh-c-1"), vm.state.value.items.map { it.id })
        assertFalse(vm.state.value.isLoading)
        assertNull(vm.state.value.errorMessage)
    }

    @Test
    fun refreshFailureWithContentKeepsItemsAndEmitsErrorWhileEmptyFailureIsInline() = runTest(testScheduler) {
        val repo = TopicContentFake().apply {
            responder = { slug, page -> pageOf(listOf(post("item-$slug-$page")), page, next = page == 1) }
        }
        val errors = mutableListOf<AppError>()
        val vm = TopicListViewModel(repo, TopicKind.CATEGORY, "a")
        // Unconfined collector: do not miss Channel emissions from trySend.
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.errors.toList(errors) }
        advanceUntilIdle()
        assertEquals(listOf("item-a-1"), vm.state.value.items.map { it.id })

        repo.failRefresh = true
        vm.onAction(TopicUiAction.Refresh)
        advanceUntilIdle()
        assertEquals(listOf("item-a-1"), vm.state.value.items.map { it.id })
        assertFalse(vm.state.value.isLoading)
        assertNull(vm.state.value.errorMessage)
        assertEquals(1, errors.size)

        repo.failBad = true
        vm.onAction(TopicUiAction.SelectCategory("bad"))
        advanceUntilIdle()
        assertEquals("bad", vm.state.value.selectedSlug)
        assertTrue(vm.state.value.items.isEmpty())
        assertFalse(vm.state.value.isLoading)
        assertTrue(vm.state.value.errorMessage != null)
        assertEquals(1, errors.size, "Empty category failure should stay inline without a duplicate snackbar")

        // Retry via Refresh after an empty failure must work.
        repo.failRefresh = false
        repo.failBad = false
        vm.onAction(TopicUiAction.Refresh)
        advanceUntilIdle()
        assertTrue(vm.state.value.errorMessage == null)
        assertEquals(listOf("item-bad-1"), vm.state.value.items.map { it.id })
    }

    @Test
    fun refreshAndNextAreIgnoredWhileInitialLoadIsRunning() = runTest(testScheduler) {
        val initialGate = CompletableDeferred<Unit>()
        val repo = TopicContentFake().apply {
            responder = { slug, page ->
                if (page == 1) {
                    initialGate.await()
                    pageOf(listOf(post("first")), page = 1, next = true)
                } else {
                    pageOf(listOf(post("second")), page = 2, next = false)
                }
            }
        }
        val vm = TopicListViewModel(repo, TopicKind.CATEGORY, "a")
        advanceUntilIdle()
        assertTrue(vm.state.value.isLoading)

        vm.onAction(TopicUiAction.Refresh)
        vm.onAction(TopicUiAction.Next)
        advanceUntilIdle()
        assertEquals(listOf(1), repo.requestedPages)
        assertEquals("a", repo.requestedSlugs.single())

        initialGate.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf("first"), vm.state.value.items.map { it.id })
        assertTrue(vm.state.value.hasNextPage)

        // Next pagination overlap is also guarded: second Next while page 2 is open is ignored.
        val nextGate = CompletableDeferred<Unit>()
        repo.nextGate = nextGate
        vm.onAction(TopicUiAction.Next)
        assertTrue(vm.state.value.isLoadingMore)
        vm.onAction(TopicUiAction.Next)
        advanceUntilIdle()
        assertEquals(listOf(1, 2), repo.requestedPages)

        nextGate.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf("first", "second"), vm.state.value.items.map { it.id })
        assertFalse(vm.state.value.isLoadingMore)
    }

    private class TopicContentFake : ContentRepository {
        var responder: suspend (String, Int) -> PostPage = { slug, page -> pageOf(listOf(post("item-$slug-$page")), page, next = false) }
        var failRefresh = false
        var failBad = false
        var nextGate: CompletableDeferred<Unit>? = null
        val requestedSlugs = mutableListOf<String>()
        val requestedPages = mutableListOf<Int>()
        var lastStartedSlug: String? = null

        override suspend fun getCategoryPage(slug: String, page: Int, forceRefresh: Boolean): PostPage {
            requestedSlugs.add(slug)
            requestedPages.add(page)
            lastStartedSlug = slug
            if (nextGate != null && page > 1) nextGate?.await()
            if (failBad && slug == "bad") error("category unavailable")
            if (failRefresh && forceRefresh) error("refresh failed")
            return responder(slug, page)
        }

        override suspend fun getCategories(): List<Category> = listOf(Category("a", "A"), Category("b", "B"))
        override suspend fun getHomePage(page: Int, forceRefresh: Boolean): PostPage = error("Unused")
        override suspend fun searchPosts(query: String, page: Int, forceRefresh: Boolean): PostPage = error("Unused")
        override suspend fun getTagPage(slug: String, page: Int, forceRefresh: Boolean): PostPage = error("Unused")
        override suspend fun getAuthorPage(authorId: String, page: Int, forceRefresh: Boolean): PostPage = error("Unused")
        override suspend fun getArchiveIndexPage(page: Int, forceRefresh: Boolean): ArchiveIndexPage = error("Unused")
        override suspend fun getPostDetail(postId: String, forceRefresh: Boolean): PostDetail = error("Unused")
        override suspend fun getPostComments(postId: String, forceRefresh: Boolean): CommentList = error("Unused")
        override fun getIndexedPostStream(postId: String): Flow<PostSummary?> = flowOf(null)
    }
}

private fun pageOf(items: List<PostSummary>, page: Int, next: Boolean) = PostPage(
    items = items,
    pagination = Pagination(current = page, total = 2, nextUrl = if (next) "/page/${page + 1}/" else null),
)

private fun post(id: String) = PostSummary(
    id = id,
    url = "/archives/$id/",
    title = "标题-$id",
    author = null,
    publishedAt = null,
    publishedLabel = "今天",
    categories = emptyList(),
    coverUrl = null,
    hot = false,
)

