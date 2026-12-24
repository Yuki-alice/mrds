package com.app.mrds.feature.feed

import com.app.mrds.core.domain.ContentRepository
import com.app.mrds.core.domain.DownloadRepository
import com.app.mrds.core.domain.LibraryRepository
import com.app.mrds.core.domain.NetworkDiagnosticsRepository
import com.app.mrds.core.domain.PreferencesRepository
import com.app.mrds.core.model.AppPreferences
import com.app.mrds.core.model.ArchiveIndexPage
import com.app.mrds.core.model.ArchiveTypeFilter
import com.app.mrds.core.model.Category
import com.app.mrds.core.model.CommentList
import com.app.mrds.core.model.DownloadTask
import com.app.mrds.core.model.DownloadedMediaItem
import com.app.mrds.core.model.FeedCardMode
import com.app.mrds.core.model.LibraryPost
import com.app.mrds.core.model.NetworkStatus
import com.app.mrds.core.model.NetworkTransport
import com.app.mrds.core.model.OfflineArchive
import com.app.mrds.core.model.OfflinePostContent
import com.app.mrds.core.model.Pagination
import com.app.mrds.core.model.PlaybackCheckpoint
import com.app.mrds.core.model.PostDetail
import com.app.mrds.core.model.PostPage
import com.app.mrds.core.model.PostSummary
import com.app.mrds.core.model.ReadingAnchor
import com.app.mrds.core.model.ReconciliationReport
import com.app.mrds.core.model.RouteHealth
import com.app.mrds.feature.feed.presentation.FeedUiAction
import com.app.mrds.feature.feed.presentation.FeedViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class FeedViewModelTest {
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
    fun reconnectOnlyRecoversAnEmptyFailedFeed() = runTest(testScheduler) {
        val repo = FakeFeedContentRepository().apply { failHome = true }
        val network = FakeNetworkDiagnosticsRepository()
        network.status.value = NetworkStatus(false, NetworkTransport.OFFLINE, 2)
        val vm = FeedViewModel(repo, FakePreferencesRepository(), network, FakeFeedDownloadRepository())
        advanceUntilIdle()
        assertTrue(vm.state.value.blockingErrorMessage != null)
        repo.failHome = false
        network.status.value = NetworkStatus(true, NetworkTransport.WIFI, 3)
        advanceUntilIdle()
        assertEquals(2, repo.homeLoads)
        assertEquals(2, vm.state.value.items.size)
        network.status.value = NetworkStatus(false, NetworkTransport.OFFLINE, 4)
        advanceUntilIdle()
        network.status.value = NetworkStatus(true, NetworkTransport.CELLULAR, 5)
        advanceUntilIdle()
        assertEquals(2, repo.homeLoads)
    }

    @Test
    fun loadsHomeFeedSwitchesCategoryPaginatesAndTogglesCardMode() = runTest(testScheduler) {
        val contentRepo = FakeFeedContentRepository()
        val prefsRepo = FakePreferencesRepository()
        val netRepo = FakeNetworkDiagnosticsRepository()
        val downloadRepo = FakeFeedDownloadRepository()

        val vm = FeedViewModel(
            contentRepository = contentRepo,
            preferencesRepository = prefsRepo,
            networkDiagnosticsRepository = netRepo,
            downloadRepository = downloadRepo,
        )
        advanceUntilIdle()

        val initial = vm.state.value
        assertFalse(initial.isInitialLoading)
        assertEquals(2, initial.categories.size)
        assertEquals(listOf("101", "102"), initial.items.map { it.id })
        assertTrue(initial.hasNextPage)

        vm.onAction(FeedUiAction.Refresh)
        vm.onAction(FeedUiAction.Refresh)
        advanceUntilIdle()
        assertEquals(1, contentRepo.refreshes)

        // Pagination
        vm.onAction(FeedUiAction.LoadNextPage)
        advanceUntilIdle()
        assertEquals(listOf("101", "102", "103"), vm.state.value.items.map { it.id })
        assertFalse(vm.state.value.hasNextPage)

        // Category switch
        vm.onAction(FeedUiAction.SelectCategory("cat-a"))
        advanceUntilIdle()
        assertEquals("cat-a", vm.state.value.selectedCategorySlug)
        assertEquals(listOf("201"), vm.state.value.items.map { it.id })

        val loads = contentRepo.homeLoads
        vm.onAction(FeedUiAction.SelectCategory(null))
        assertEquals(listOf("101", "102", "103"), vm.state.value.items.map { it.id })
        advanceUntilIdle()
        assertEquals(loads, contentRepo.homeLoads)

        // Card mode toggle persists
        vm.onAction(FeedUiAction.ToggleCardMode)
        advanceUntilIdle()
        assertEquals(FeedCardMode.LARGE, vm.state.value.cardMode)
        assertEquals(FeedCardMode.LARGE, prefsRepo.getPreferences().feedCardMode)
    }

    @Test
    fun loadMoreFailureKeepsItemsInInlineErrorAndRetriesLoadNextPage() = runTest(testScheduler) {
        val repo = FakeFeedContentRepository()
        val errors = mutableListOf<com.app.mrds.core.error.AppError>()
        val vm = FeedViewModel(
            contentRepository = repo,
            preferencesRepository = FakePreferencesRepository(),
            networkDiagnosticsRepository = FakeNetworkDiagnosticsRepository(),
            downloadRepository = FakeFeedDownloadRepository(),
        )
        // Unconfined collector: do not miss Channel emissions from trySend.
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.errors.toList(errors) }
        advanceUntilIdle()
        assertEquals(listOf("101", "102"), vm.state.value.items.map { it.id })

        repo.failNextPage = true
        vm.onAction(FeedUiAction.LoadNextPage)
        assertTrue(vm.state.value.isLoadingMore)
        advanceUntilIdle()

        assertEquals(listOf("101", "102"), vm.state.value.items.map { it.id })
        assertFalse(vm.state.value.isLoadingMore)
        assertTrue(vm.state.value.hasNextPage)
        assertTrue(vm.state.value.loadMoreErrorMessage != null)
        assertTrue(errors.isEmpty(), "Pagination errors must stay inline instead of emitting a Refresh snackbar")
        assertEquals(1, repo.pageTwoLoads)

        repo.failNextPage = false
        vm.onAction(FeedUiAction.LoadNextPage)
        advanceUntilIdle()
        assertEquals(listOf("101", "102", "103"), vm.state.value.items.map { it.id })
        assertTrue(vm.state.value.loadMoreErrorMessage == null)
        assertFalse(vm.state.value.hasNextPage)
        assertTrue(errors.isEmpty())
        assertEquals(0, repo.refreshes)
    }

    @Test
    fun refreshOrCategorySwitchClearsInlineLoadMoreError() = runTest(testScheduler) {
        val repo = FakeFeedContentRepository()
        val vm = FeedViewModel(
            contentRepository = repo,
            preferencesRepository = FakePreferencesRepository(),
            networkDiagnosticsRepository = FakeNetworkDiagnosticsRepository(),
            downloadRepository = FakeFeedDownloadRepository(),
        )
        advanceUntilIdle()
        repo.failNextPage = true
        vm.onAction(FeedUiAction.LoadNextPage)
        advanceUntilIdle()
        assertTrue(vm.state.value.loadMoreErrorMessage != null)

        vm.onAction(FeedUiAction.Refresh)
        advanceUntilIdle()
        assertTrue(vm.state.value.loadMoreErrorMessage == null)

        repo.failNextPage = true
        assertTrue(vm.state.value.hasNextPage)
        vm.onAction(FeedUiAction.LoadNextPage)
        advanceUntilIdle()
        assertTrue(vm.state.value.loadMoreErrorMessage != null)
        vm.onAction(FeedUiAction.SelectCategory("cat-a"))
        advanceUntilIdle()
        assertTrue(vm.state.value.loadMoreErrorMessage == null)
        assertEquals(listOf("201"), vm.state.value.items.map { it.id })
    }

    @Test
    fun historyStreamUpdatesReadPostIdsWithoutOverwritingFeedItems() = runTest(testScheduler) {
        val library = FakeFeedLibraryRepository().apply {
            history.value = listOf(historyPost("101"))
        }
        val vm = FeedViewModel(
            contentRepository = FakeFeedContentRepository(),
            preferencesRepository = FakePreferencesRepository(),
            networkDiagnosticsRepository = FakeNetworkDiagnosticsRepository(),
            downloadRepository = FakeFeedDownloadRepository(),
            libraryRepository = library,
        )
        advanceUntilIdle()
        assertEquals(setOf("101"), vm.state.value.readPostIds)
        assertEquals(listOf("101", "102"), vm.state.value.items.map { it.id })

        library.history.value = listOf(historyPost("101"), historyPost("103"))
        advanceUntilIdle()
        assertEquals(setOf("101", "103"), vm.state.value.readPostIds)
        assertEquals(listOf("101", "102"), vm.state.value.items.map { it.id })
    }
}

private class FakeFeedLibraryRepository : LibraryRepository {
    val history = MutableStateFlow<List<LibraryPost>>(emptyList())
    override fun getFavoritesStream(): Flow<List<LibraryPost>> = flowOf(emptyList())
    override fun getWatchLaterStream(): Flow<List<LibraryPost>> = flowOf(emptyList())
    override fun getHistoryStream(): Flow<List<LibraryPost>> = history
    override fun getLibraryPostStream(postId: String): Flow<LibraryPost?> = flowOf(null)
    override suspend fun toggleFavorite(post: PostSummary): Boolean = false
    override suspend fun setFavorite(post: PostSummary, favorite: Boolean) = Unit
    override suspend fun toggleWatchLater(post: PostSummary): Boolean = false
    override suspend fun setWatchLater(post: PostSummary, watchLater: Boolean) = Unit
    override suspend fun recordHistory(post: PostSummary) = Unit
    override suspend fun removeHistory(postId: String) = Unit
    override suspend fun clearHistory() = Unit
    override fun getReadingAnchorStream(postId: String): Flow<ReadingAnchor?> = flowOf(null)
    override suspend fun getReadingAnchor(postId: String): ReadingAnchor? = null
    override suspend fun saveReadingAnchor(anchor: ReadingAnchor) = Unit
    override suspend fun clearReadingAnchor(postId: String) = Unit
    override suspend fun getPlaybackCheckpoint(postId: String, mediaId: String): PlaybackCheckpoint? = null
    override suspend fun savePlaybackCheckpoint(checkpoint: PlaybackCheckpoint) = Unit
    override suspend fun clearPlaybackCheckpoint(postId: String, mediaId: String) = Unit
}

private fun historyPost(id: String) = LibraryPost(
    postId = id,
    title = "文章$id",
    author = "Tester",
    coverUrl = null,
    categories = listOf("频道A"),
    favoriteAt = null,
    watchLaterAt = null,
    lastOpenedAt = kotlin.time.Instant.fromEpochMilliseconds(1L),
    updatedAt = kotlin.time.Instant.fromEpochMilliseconds(1L),
)

internal class FakeFeedContentRepository : ContentRepository {
    var failHome = false
    var failNextPage = false
    var homeLoads = 0
    var pageTwoLoads = 0
    var refreshes = 0
    override suspend fun getCategories(): List<Category> = listOf(
        Category("cat-a", "频道A"),
        Category("cat-b", "频道B"),
    )

    override suspend fun getHomePage(page: Int, forceRefresh: Boolean): PostPage {
        homeLoads++
        if (failHome) error("offline")
        if (forceRefresh) refreshes++
        return when (page) {
            1 -> PostPage(
                items = listOf(samplePost("101", "第一篇"), samplePost("102", "第二篇")),
                pagination = Pagination(current = 1, total = 2, nextUrl = "/page/2/"),
            )
            else -> {
                pageTwoLoads++
                if (failNextPage) error("page 2 offline")
                PostPage(
                    items = listOf(samplePost("103", "第三篇")),
                    pagination = Pagination(current = 2, total = 2, nextUrl = null),
                )
            }
        }
    }

    override suspend fun getCategoryPage(slug: String, page: Int, forceRefresh: Boolean): PostPage = PostPage(
        items = listOf(samplePost("201", "分类篇")),
        pagination = Pagination(current = 1, total = 1, nextUrl = null),
    )

    override suspend fun searchPosts(query: String, page: Int, forceRefresh: Boolean): PostPage = error("Unused")
    override suspend fun getTagPage(slug: String, page: Int, forceRefresh: Boolean): PostPage = error("Unused")
    override suspend fun getAuthorPage(authorId: String, page: Int, forceRefresh: Boolean): PostPage = error("Unused")
    override suspend fun getArchiveIndexPage(page: Int, forceRefresh: Boolean): ArchiveIndexPage = error("Unused")
    override suspend fun getPostDetail(postId: String, forceRefresh: Boolean): PostDetail = error("Unused")
    override suspend fun getPostComments(postId: String, forceRefresh: Boolean): CommentList = error("Unused")
    override fun getIndexedPostStream(postId: String): Flow<PostSummary?> = flowOf(null)
}

internal class FakePreferencesRepository : PreferencesRepository {
    private val flow = MutableStateFlow(AppPreferences())
    override fun getPreferencesStream(): Flow<AppPreferences> = flow
    override suspend fun getPreferences(): AppPreferences = flow.value
    override suspend fun updatePreferences(transform: (AppPreferences) -> AppPreferences) {
        flow.update(transform)
    }
    override suspend fun addRecentSearch(query: String) = Unit
    override suspend fun removeRecentSearch(query: String) = Unit
    override suspend fun clearRecentSearches() = Unit
}

internal class FakeNetworkDiagnosticsRepository : NetworkDiagnosticsRepository {
    val status = MutableStateFlow(NetworkStatus(connected = true, transport = NetworkTransport.WIFI, generation = 1L))
    override fun getNetworkStatusStream(): Flow<NetworkStatus> = status
    override fun getMetricsStream() = flowOf(com.app.mrds.core.model.NetworkMetrics())
    override suspend fun getRouteHealth(): List<RouteHealth> = emptyList()
    override suspend fun refreshRoutes(): List<RouteHealth> = emptyList()
}

internal class FakeFeedDownloadRepository : DownloadRepository {
    override fun getTasksStream(): Flow<List<DownloadTask>> = flowOf(emptyList())
    override fun getPostTasksStream(postId: String): Flow<List<DownloadTask>> = flowOf(emptyList())
    override fun getArchivesStream(): Flow<List<OfflineArchive>> = flowOf(emptyList())
    override fun getArchiveStream(postId: String): Flow<OfflineArchive?> = flowOf(null)
    override fun searchArchivesStream(query: String, filter: ArchiveTypeFilter): Flow<List<OfflineArchive>> = flowOf(emptyList())
    override fun getDownloadedVideosStream(query: String): Flow<List<DownloadedMediaItem>> = flowOf(emptyList())
    override fun getDownloadedImagesStream(query: String): Flow<List<DownloadedMediaItem>> = flowOf(emptyList())
    override suspend fun enqueueImage(post: PostDetail, mediaId: String): DownloadTask = error("Unused")
    override suspend fun enqueueVideo(post: PostDetail, mediaId: String): DownloadTask = error("Unused")
    override suspend fun enqueueFullPost(post: PostDetail): DownloadTask = error("Unused")
    override suspend fun pauseTask(taskId: String) = Unit
    override suspend fun resumeTask(taskId: String) = Unit
    override suspend fun retryTask(taskId: String) = Unit
    override suspend fun cancelTask(taskId: String) = Unit
    override suspend fun removeTask(taskId: String) = Unit
    override suspend fun pauseAll() = Unit
    override suspend fun resumeAll() = Unit
    override suspend fun deleteArchive(postId: String) = Unit
    override suspend fun deleteMediaAsset(postId: String, mediaId: String) = Unit
    override suspend fun loadOfflinePost(postId: String): OfflinePostContent? = null
    override suspend fun reconcileArchives(): ReconciliationReport =
        ReconciliationReport(0, 0, emptyList(), emptyList(), emptyList())
    override suspend fun repairAsset(postId: String, mediaId: String, freshSourceUrl: String?): OfflineArchive = error("Unused")
}

private fun samplePost(id: String, title: String) = PostSummary(
    id = id,
    url = "/archives/$id/",
    title = title,
    author = "Tester",
    publishedAt = null,
    publishedLabel = "今天",
    categories = listOf("频道A"),
    coverUrl = null,
    hot = false,
)
