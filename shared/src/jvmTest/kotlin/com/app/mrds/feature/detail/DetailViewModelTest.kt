package com.app.mrds.feature.detail

import com.app.mrds.core.domain.ContentRepository
import com.app.mrds.core.domain.DownloadRepository
import com.app.mrds.core.domain.ArchiveFileSystem
import com.app.mrds.core.domain.LibraryRepository
import com.app.mrds.core.domain.PreferencesRepository
import com.app.mrds.core.model.AppPreferences
import com.app.mrds.core.model.AnchorRestoreMode
import com.app.mrds.core.model.ArchiveAsset
import com.app.mrds.core.model.ArchiveAssetKind
import com.app.mrds.core.model.ArchiveIndexPage
import com.app.mrds.core.model.ArchiveTypeFilter
import com.app.mrds.core.model.Category
import com.app.mrds.core.model.CommentList
import com.app.mrds.core.model.DownloadTask
import com.app.mrds.core.model.DownloadedMediaItem
import com.app.mrds.core.model.LibraryPost
import com.app.mrds.core.model.OfflineArchive
import com.app.mrds.core.model.OfflinePostContent
import com.app.mrds.core.model.Pagination
import com.app.mrds.core.model.PlaybackCheckpoint
import com.app.mrds.core.model.PostBlock
import com.app.mrds.core.model.PostDetail
import com.app.mrds.core.model.PostPage
import com.app.mrds.core.model.PostSummary
import com.app.mrds.core.model.ReadingAnchor
import com.app.mrds.core.model.ReconciliationReport
import com.app.mrds.core.model.VideoQuality
import com.app.mrds.core.model.VideoSource
import com.app.mrds.feature.detail.presentation.DetailUiAction
import com.app.mrds.feature.detail.presentation.DetailUiEffect
import com.app.mrds.feature.detail.presentation.DetailViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock

@OptIn(ExperimentalCoroutinesApi::class)
class DetailViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun clickingVideoOpensInlineSessionAndFullscreenIsStateDriven() = runTest {
        val vm = createViewModel()
        advanceUntilIdle()
        assertNotNull(vm.state.value.detail)

        vm.onAction(DetailUiAction.ClickVideo("v1", "https://example.com/v1.m3u8"))
        advanceUntilIdle()
        val session = vm.state.value.activeVideo
        assertNotNull(session)
        assertEquals("v1", session.mediaId)
        assertEquals("https://example.com/v1.m3u8", session.uri)
        assertFalse(vm.state.value.videoFullscreen)

        vm.onAction(DetailUiAction.ToggleVideoFullscreen)
        assertTrue(vm.state.value.videoFullscreen)
        vm.onAction(DetailUiAction.ToggleVideoFullscreen)
        assertFalse(vm.state.value.videoFullscreen)

        vm.onAction(DetailUiAction.ToggleVideoFullscreen)
        vm.onAction(DetailUiAction.CloseVideoPlayer)
        assertNull(vm.state.value.activeVideo)
        assertFalse(vm.state.value.videoFullscreen)
    }

    @Test
    fun fullscreenToggleWithoutActiveVideoIsNoOp() = runTest {
        val vm = createViewModel()
        advanceUntilIdle()
        vm.onAction(DetailUiAction.ToggleVideoFullscreen)
        assertFalse(vm.state.value.videoFullscreen)
    }

    @Test
    fun downloadVideoEnqueuesThatMedia() = runTest {
        val downloads = FakeDetailDownloadRepository()
        val vm = createViewModel(downloads = downloads)
        advanceUntilIdle()

        vm.onAction(DetailUiAction.DownloadVideo("v1"))
        advanceUntilIdle()
        assertEquals(listOf("v1"), downloads.enqueuedVideoIds)

        vm.onAction(DetailUiAction.DownloadVideo("missing"))
        advanceUntilIdle()
        assertEquals(listOf("v1"), downloads.enqueuedVideoIds)
    }

    @Test
    fun checkpointActionsReachTheLibraryRepository() = runTest {
        val library = FakeDetailLibraryRepository()
        val vm = createViewModel(library = library)
        advanceUntilIdle()

        vm.onAction(DetailUiAction.SaveVideoCheckpoint("v1", 15_000L, true))
        advanceUntilIdle()
        assertEquals(15_000L, library.saved.single().positionMs)
        assertTrue(library.saved.single().playWhenReady)

        vm.onAction(DetailUiAction.ClearVideoCheckpoint("v1"))
        advanceUntilIdle()
        assertEquals(listOf("v1"), library.cleared)
    }

    @Test
    fun retryVideoBumpsReloadTokenOnlyWithAnActiveVideo() = runTest {
        val vm = createViewModel()
        advanceUntilIdle()
        vm.onAction(DetailUiAction.RetryVideo)
        assertEquals(0, vm.state.value.videoReloadToken)

        vm.onAction(DetailUiAction.ClickVideo("v1", "https://example.com/v1.m3u8"))
        advanceUntilIdle()
        vm.onAction(DetailUiAction.RetryVideo)
        advanceUntilIdle()
        assertEquals(1, vm.state.value.videoReloadToken)
    }

    @Test
    fun offlineVideoAssetResolvesToFileUri() = runTest {
        val downloads = videoArchive()
        val vm = createViewModel(downloads = downloads, archiveFileSystem = FakeArchiveFileSystem())
        advanceUntilIdle()
        vm.onAction(DetailUiAction.ClickVideo("v1", "https://example.com/v1.m3u8"))
        advanceUntilIdle()
        assertEquals(
            "file:///C:/archives/100/videos/v1/index.m3u8",
            vm.state.value.activeVideo?.uri,
        )
    }

    @Test
    fun missingOfflineVideoFallsBackToOnlineSource() = runTest {
        val files = object : ArchiveFileSystem by FakeArchiveFileSystem() {
            override suspend fun exists(relativePath: String) = false
        }
        val vm = createViewModel(downloads = videoArchive(), archiveFileSystem = files)
        advanceUntilIdle()
        val online = "https://example.com/v1.m3u8"
        vm.onAction(DetailUiAction.ClickVideo("v1", online))
        advanceUntilIdle()
        assertEquals(online, vm.state.value.activeVideo?.uri)
    }

    @Test
    fun onlyExistingImagesAreResolvedForOfflineReading() = runTest {
        val downloads = FakeDetailDownloadRepository().apply {
            offlinePost = OfflinePostContent(
                post = sampleVideoDetail,
                assets = listOf("img-0", "img-1").associateWith { id ->
                    ArchiveAsset(
                        mediaId = id,
                        kind = ArchiveAssetKind.IMAGE,
                        sourceUrl = "https://example.com/$id.jpg",
                        relativePath = "100/images/$id.jpg",
                        manifestPath = null,
                        bytes = 1L,
                        sha256 = "a".repeat(64),
                    )
                },
                archivedAt = kotlin.time.Instant.fromEpochMilliseconds(0),
            )
        }
        val files = object : ArchiveFileSystem by FakeArchiveFileSystem() {
            override suspend fun exists(relativePath: String) = relativePath.endsWith("img-0.jpg")
        }
        val vm = createViewModel(downloads = downloads, archiveFileSystem = files)
        advanceUntilIdle()
        assertEquals(mapOf("img-0" to "C:/archives/100/images/img-0.jpg"), vm.state.value.localImagePaths)
    }

    @Test
    fun tallImageDoubleTapScaleFollowsPreferencesStream() = runTest {
        val preferences = FakeDetailPreferencesRepository(AppPreferences(tallImageDoubleTapScale = 2.0f))
        val vm = createViewModel(preferences = preferences)
        advanceUntilIdle()
        assertEquals(2.0f, vm.state.value.tallImageDoubleTapScale)

        preferences.updatePreferences { it.copy(tallImageDoubleTapScale = 3.5f) }
        advanceUntilIdle()
        assertEquals(3.5f, vm.state.value.tallImageDoubleTapScale)
    }

    @Test
    fun autoAnchorOnLoadDismissesBannerAndEmitsScrollOnce() = runTest {
        val anchor = ReadingAnchor(
            postId = "100",
            blockId = "b3",
            offsetFraction = 0.25f,
            updatedAt = kotlin.time.Instant.fromEpochMilliseconds(0),
        )
        val library = FakeDetailLibraryRepository(initialAnchor = anchor)
        val preferences = FakeDetailPreferencesRepository(
            AppPreferences(anchorRestoreMode = AnchorRestoreMode.AUTO_OFFLINE_AND_HISTORY),
        )
        val vm = createViewModel(library = library, preferences = preferences)
        advanceUntilIdle()

        assertTrue(vm.state.value.anchorBannerDismissed)
        assertEquals(
            DetailUiEffect.ScrollToBlock("b3", 0.25f),
            withTimeoutOrNull(5_000) { vm.effect.first() },
        )
    }

    @Test
    fun autoAnchorArrivingAfterLoadDismissesBannerAndBannerModeKeepsItVisible() = runTest {
        val library = FakeDetailLibraryRepository()
        val preferences = FakeDetailPreferencesRepository(
            AppPreferences(anchorRestoreMode = AnchorRestoreMode.AUTO_OFFLINE_AND_HISTORY),
        )
        val vm = createViewModel(library = library, preferences = preferences)
        advanceUntilIdle()
        assertFalse(vm.state.value.anchorBannerDismissed)

        library.anchorFlow.value = ReadingAnchor(
            postId = "100",
            blockId = "b4",
            offsetFraction = 0.5f,
            updatedAt = kotlin.time.Instant.fromEpochMilliseconds(0),
        )
        advanceUntilIdle()
        assertTrue(vm.state.value.anchorBannerDismissed)
        assertEquals(
            DetailUiEffect.ScrollToBlock("b4", 0.5f),
            withTimeoutOrNull(5_000) { vm.effect.first() },
        )

        val bannerLibrary = FakeDetailLibraryRepository(
            initialAnchor = ReadingAnchor(
                postId = "100",
                blockId = "b3",
                offsetFraction = 0.5f,
                updatedAt = kotlin.time.Instant.fromEpochMilliseconds(0),
            ),
        )
        val bannerVm = createViewModel(
            library = bannerLibrary,
            preferences = FakeDetailPreferencesRepository(AppPreferences(anchorRestoreMode = AnchorRestoreMode.BANNER)),
        )
        advanceUntilIdle()
        assertFalse(bannerVm.state.value.anchorBannerDismissed)
        assertNull(withTimeoutOrNull(50) { bannerVm.effect.first() })
    }

    private fun videoArchive() = FakeDetailDownloadRepository().apply {
        offlinePost = OfflinePostContent(
            post = sampleVideoDetail,
            assets = mapOf(
                "v1" to ArchiveAsset(
                    mediaId = "v1",
                    kind = ArchiveAssetKind.VIDEO_HLS,
                    sourceUrl = "https://example.com/v1.m3u8",
                    relativePath = "100/videos/v1/index.m3u8",
                    manifestPath = "100/videos/v1/manifest.json",
                    bytes = 1L,
                    sha256 = "a".repeat(64),
                ),
            ),
            archivedAt = kotlin.time.Instant.fromEpochMilliseconds(0),
        )
    }

    private fun createViewModel(
        downloads: FakeDetailDownloadRepository = FakeDetailDownloadRepository(),
        library: FakeDetailLibraryRepository = FakeDetailLibraryRepository(),
        preferences: FakeDetailPreferencesRepository = FakeDetailPreferencesRepository(),
        archiveFileSystem: ArchiveFileSystem? = null,
    ): DetailViewModel = DetailViewModel(
        contentRepository = FakeDetailContentRepository(),
        libraryRepository = library,
        downloadRepository = downloads,
        preferencesRepository = preferences,
        clock = Clock.System,
        postId = "100",
        initialTitle = "视频测试帖",
        initialCoverUrl = null,
        openCommentsInitially = false,
        archiveFileSystem = archiveFileSystem,
    )
}

internal val sampleVideoDetail = PostDetail(
    id = "100",
    title = "视频测试帖",
    author = "tester",
    authorId = "1",
    publishedAt = null,
    publishedLabel = "今天",
    categories = emptyList(),
    tags = emptyList(),
    blocks = listOf(
        PostBlock.Text("b1", "正文", "paragraph"),
        PostBlock.Image("b3", "img-0", "https://example.com/img-0.jpg", ""),
        PostBlock.Image("b4", "img-1", "https://example.com/img-1.jpg", ""),
        PostBlock.Video(
            blockId = "b2",
            mediaId = "v1",
            sources = listOf(VideoSource(VideoQuality.H264, com.app.mrds.core.model.VideoFormat.HLS, "https://example.com/v1.m3u8")),
        ),
    ),
    filteredNodes = 0,
)

private class FakeDetailContentRepository : ContentRepository {
    override suspend fun getHomePage(page: Int, forceRefresh: Boolean): PostPage = error("Unused")
    override suspend fun getCategories(): List<Category> = emptyList()
    override suspend fun getCategoryPage(slug: String, page: Int, forceRefresh: Boolean): PostPage = error("Unused")
    override suspend fun searchPosts(query: String, page: Int, forceRefresh: Boolean): PostPage = error("Unused")
    override suspend fun getTagPage(slug: String, page: Int, forceRefresh: Boolean): PostPage = error("Unused")
    override suspend fun getAuthorPage(authorId: String, page: Int, forceRefresh: Boolean): PostPage = error("Unused")
    override suspend fun getArchiveIndexPage(page: Int, forceRefresh: Boolean): ArchiveIndexPage = error("Unused")
    override suspend fun getPostDetail(postId: String, forceRefresh: Boolean): PostDetail = sampleVideoDetail
    override suspend fun getPostComments(postId: String, forceRefresh: Boolean): CommentList =
        CommentList(count = 0, topLevel = 0, items = emptyList())
    override fun getIndexedPostStream(postId: String): Flow<PostSummary?> = flowOf(null)
}

private class FakeDetailLibraryRepository(initialAnchor: ReadingAnchor? = null) : LibraryRepository {
    val saved = mutableListOf<PlaybackCheckpoint>()
    val cleared = mutableListOf<String>()
    val anchorFlow = MutableStateFlow<ReadingAnchor?>(initialAnchor)

    override fun getFavoritesStream(): Flow<List<LibraryPost>> = flowOf(emptyList())
    override fun getWatchLaterStream(): Flow<List<LibraryPost>> = flowOf(emptyList())
    override fun getHistoryStream(): Flow<List<LibraryPost>> = flowOf(emptyList())
    override fun getLibraryPostStream(postId: String): Flow<LibraryPost?> = flowOf(null)
    override suspend fun toggleFavorite(post: PostSummary): Boolean = false
    override suspend fun setFavorite(post: PostSummary, favorite: Boolean) = Unit
    override suspend fun toggleWatchLater(post: PostSummary): Boolean = false
    override suspend fun setWatchLater(post: PostSummary, watchLater: Boolean) = Unit
    override suspend fun recordHistory(post: PostSummary) = Unit
    override suspend fun removeHistory(postId: String) = Unit
    override suspend fun clearHistory() = Unit
    override fun getReadingAnchorStream(postId: String): Flow<ReadingAnchor?> = anchorFlow
    override suspend fun getReadingAnchor(postId: String): ReadingAnchor? = null
    override suspend fun saveReadingAnchor(anchor: ReadingAnchor) = Unit
    override suspend fun clearReadingAnchor(postId: String) = Unit
    override suspend fun getPlaybackCheckpoint(postId: String, mediaId: String): PlaybackCheckpoint? = null
    override suspend fun savePlaybackCheckpoint(checkpoint: PlaybackCheckpoint) {
        saved.add(checkpoint)
    }
    override suspend fun clearPlaybackCheckpoint(postId: String, mediaId: String) {
        cleared.add(mediaId)
    }
}

internal class FakeDetailDownloadRepository : DownloadRepository {
    val enqueuedVideoIds = mutableListOf<String>()
    var offlinePost: OfflinePostContent? = null

    override fun getTasksStream(): Flow<List<DownloadTask>> = flowOf(emptyList())
    override fun getPostTasksStream(postId: String): Flow<List<DownloadTask>> = flowOf(emptyList())
    override fun getArchivesStream(): Flow<List<OfflineArchive>> = flowOf(emptyList())
    override fun getArchiveStream(postId: String): Flow<OfflineArchive?> = flowOf(null)
    override fun searchArchivesStream(query: String, filter: ArchiveTypeFilter): Flow<List<OfflineArchive>> = flowOf(emptyList())
    override fun getDownloadedVideosStream(query: String): Flow<List<DownloadedMediaItem>> = flowOf(emptyList())
    override fun getDownloadedImagesStream(query: String): Flow<List<DownloadedMediaItem>> = flowOf(emptyList())
    override suspend fun enqueueImage(post: PostDetail, mediaId: String): DownloadTask = error("Unused")
    override suspend fun enqueueVideo(post: PostDetail, mediaId: String): DownloadTask {
        enqueuedVideoIds.add(mediaId)
        return DownloadTask(
            taskId = "task-$mediaId",
            parentTaskId = null,
            postId = post.id,
            mediaId = mediaId,
            kind = com.app.mrds.core.model.DownloadKind.VIDEO_HLS,
            title = post.title,
            sourceUrl = null,
            relativePath = null,
            state = com.app.mrds.core.model.DownloadState.QUEUED,
            bytesDownloaded = 0L,
            totalBytes = null,
            stopReason = 0,
            failureReason = null,
            createdAt = kotlin.time.Instant.fromEpochMilliseconds(0),
            updatedAt = kotlin.time.Instant.fromEpochMilliseconds(0),
        )
    }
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
    override suspend fun loadOfflinePost(postId: String): OfflinePostContent? = offlinePost
    override suspend fun reconcileArchives(): ReconciliationReport =
        ReconciliationReport(0, 0, emptyList(), emptyList(), emptyList())
    override suspend fun repairAsset(postId: String, mediaId: String, freshSourceUrl: String?): OfflineArchive = error("Unused")
}

internal class FakeArchiveFileSystem : ArchiveFileSystem {
    override suspend fun readText(relativePath: String): String? = null
    override suspend fun writeTextAtomic(relativePath: String, content: String) = Unit
    override suspend fun writeBytesAtomic(relativePath: String, bytes: ByteArray) = Unit
    override suspend fun fileSize(relativePath: String): Long? = null
    override suspend fun sha256Hex(relativePath: String): String? = null
    override suspend fun exists(relativePath: String): Boolean = true
    override suspend fun deleteRecursively(relativePath: String) = Unit
    override suspend fun resolveAbsolutePath(relativePath: String): String = "C:/archives/$relativePath"
    override suspend fun availableStorageBytes(): Long? = null
}

private class FakeDetailPreferencesRepository(initial: AppPreferences = AppPreferences()) : PreferencesRepository {
    private val flow = MutableStateFlow(initial)
    override fun getPreferencesStream(): Flow<AppPreferences> = flow
    override suspend fun getPreferences(): AppPreferences = flow.value
    override suspend fun updatePreferences(transform: (AppPreferences) -> AppPreferences) {
        flow.update(transform)
    }
    override suspend fun addRecentSearch(query: String) = Unit
    override suspend fun removeRecentSearch(query: String) = Unit
    override suspend fun clearRecentSearches() = Unit
}
