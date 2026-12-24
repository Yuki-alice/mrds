package com.app.mrds.feature.detail.presentation

import com.app.mrds.core.domain.LibraryRepository
import com.app.mrds.core.domain.LocalPlaybackUriResolver
import com.app.mrds.core.model.ArchiveAsset
import com.app.mrds.core.model.ArchiveAssetKind
import com.app.mrds.core.model.AppPreferences
import com.app.mrds.core.model.LibraryPost
import com.app.mrds.core.model.OfflinePostContent
import com.app.mrds.core.model.PlaybackCheckpoint
import com.app.mrds.core.model.PostBlock
import com.app.mrds.core.model.PostSummary
import com.app.mrds.core.model.ReadingAnchor
import com.app.mrds.feature.detail.FakeArchiveFileSystem
import com.app.mrds.feature.detail.FakeDetailDownloadRepository
import com.app.mrds.feature.detail.sampleVideoDetail
import com.app.mrds.feature.feed.FakePreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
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
class DownloadedMediaViewerViewModelTest {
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
    fun resolvesLocalVideoAssetPath() = runTest {
        val library = RecordingLibraryRepository()
        val downloads = FakeDetailDownloadRepository().apply {
            offlinePost = OfflinePostContent(
                post = sampleVideoDetail,
                assets = mapOf(
                    "v1" to videoAsset("v1", ArchiveAssetKind.VIDEO_HLS),
                ),
                archivedAt = kotlin.time.Instant.fromEpochMilliseconds(0),
            )
        }
        val vm = createViewModel(downloads, library)
        advanceUntilIdle()

        val state = vm.state.value
        assertFalse(state.isLoading)
        assertEquals("视频测试帖", state.title)
        assertEquals("C:/archives/100/videos/v1/index.m3u8", state.absolutePath)
        assertTrue(state.isVideo)
        assertEquals(listOf("v1"), state.videos.map { it.mediaId })
    }

    @Test
    fun appliesLocalPlaybackUriResolverForHlsAndFallsBackForMp4() = runTest {
        val downloads = FakeDetailDownloadRepository().apply {
            offlinePost = OfflinePostContent(
                post = sampleVideoDetail,
                assets = mapOf(
                    "v1" to videoAsset("v1", ArchiveAssetKind.VIDEO_HLS),
                    "v2" to videoAsset("v2", ArchiveAssetKind.VIDEO_MP4),
                ),
                archivedAt = kotlin.time.Instant.fromEpochMilliseconds(0),
            )
        }
        val vm = createViewModel(
            downloads,
            RecordingLibraryRepository(),
            localPlaybackUriResolver = LocalPlaybackUriResolver { path, isHls ->
                if (isHls) "http://127.0.0.1:54321/d1/index.m3u8" else null
            },
        )
        advanceUntilIdle()

        val videos = vm.state.value.videos
        val hls = videos.first { it.mediaId == "v1" }
        val mp4 = videos.first { it.mediaId == "v2" }
        assertEquals("http://127.0.0.1:54321/d1/index.m3u8", hls.playbackUri)
        assertTrue(mp4.playbackUri?.startsWith("file:") == true)
    }

    @Test
    fun missingAssetShowsError() = runTest {
        val vm = createViewModel(FakeDetailDownloadRepository(), RecordingLibraryRepository(), mediaId = "missing", isVideo = false)
        advanceUntilIdle()

        assertFalse(vm.state.value.isLoading)
        assertEquals("找不到该本地媒体文件", vm.state.value.errorMessage)
    }

    @Test
    fun buildsMultiVideoListInBlockOrderAndKeepsClickedVideoSelected() = runTest {
        val downloads = FakeDetailDownloadRepository().apply {
            offlinePost = OfflinePostContent(
                post = sampleVideoDetail.copy(
                    blocks = listOf(
                        PostBlock.Video("b2", "v2", sources = emptyList()),
                        PostBlock.Text("bt", "正文", "paragraph"),
                        PostBlock.Video("b1", "v1", sources = emptyList()),
                    ),
                ),
                assets = linkedMapOf(
                    "v1" to videoAsset("v1", ArchiveAssetKind.VIDEO_HLS),
                    "extra" to videoAsset("extra", ArchiveAssetKind.VIDEO_MP4),
                    "v2" to videoAsset("v2", ArchiveAssetKind.VIDEO_HLS),
                    "img" to videoAsset("img", ArchiveAssetKind.IMAGE),
                ),
                archivedAt = kotlin.time.Instant.fromEpochMilliseconds(0),
            )
        }
        val library = RecordingLibraryRepository().apply {
            checkpoints["100" to "v1"] = PlaybackCheckpoint("100", "v1", 12_500L, playWhenReady = false)
        }

        val vm = createViewModel(downloads, library, mediaId = "v1", isVideo = true)
        advanceUntilIdle()

        val state = vm.state.value
        assertEquals(listOf("v2", "v1", "extra"), state.videos.map { it.mediaId })
        assertEquals("v1", state.mediaId)
        assertEquals("C:/archives/100/videos/v1/index.m3u8", state.absolutePath)
        assertEquals(12_500L, state.videoStartPositionMs)
    }

    @Test
    fun selectVideoSwitchesMediaAndLoadsItsCheckpoint() = runTest {
        val downloads = FakeDetailDownloadRepository().apply {
            offlinePost = OfflinePostContent(
                post = sampleVideoDetail.copy(
                    blocks = listOf(
                        PostBlock.Video("b1", "v1", sources = emptyList()),
                        PostBlock.Video("b2", "v2", sources = emptyList()),
                    ),
                ),
                assets = linkedMapOf(
                    "v1" to videoAsset("v1", ArchiveAssetKind.VIDEO_HLS),
                    "v2" to videoAsset("v2", ArchiveAssetKind.VIDEO_MP4),
                ),
                archivedAt = kotlin.time.Instant.fromEpochMilliseconds(0),
            )
        }
        val library = RecordingLibraryRepository().apply {
            checkpoints["100" to "v2"] = PlaybackCheckpoint("100", "v2", 45_000L, playWhenReady = true)
        }
        val vm = createViewModel(downloads, library, mediaId = "v1", isVideo = true)
        advanceUntilIdle()

        vm.onAction(DownloadedMediaViewerUiAction.SelectVideo("v2"))
        advanceUntilIdle()

        assertEquals("v2", vm.state.value.mediaId)
        assertEquals("C:/archives/100/videos/v2/video.mp4", vm.state.value.absolutePath)
        assertEquals(45_000L, vm.state.value.videoStartPositionMs)

        vm.onAction(DownloadedMediaViewerUiAction.SelectVideo("unknown"))
        advanceUntilIdle()
        assertEquals("v2", vm.state.value.mediaId)
    }

    @Test
    fun checkpointSaveAndClearIgnoreNonCurrentVideoCallbacks() = runTest {
        val downloads = FakeDetailDownloadRepository().apply {
            offlinePost = OfflinePostContent(
                post = sampleVideoDetail.copy(
                    blocks = listOf(
                        PostBlock.Video("b1", "v1", sources = emptyList()),
                        PostBlock.Video("b2", "v2", sources = emptyList()),
                    ),
                ),
                assets = linkedMapOf(
                    "v1" to videoAsset("v1", ArchiveAssetKind.VIDEO_HLS),
                    "v2" to videoAsset("v2", ArchiveAssetKind.VIDEO_HLS),
                ),
                archivedAt = kotlin.time.Instant.fromEpochMilliseconds(0),
            )
        }
        val library = RecordingLibraryRepository()
        val vm = createViewModel(downloads, library, mediaId = "v1", isVideo = true)
        advanceUntilIdle()

        vm.onAction(DownloadedMediaViewerUiAction.SaveVideoCheckpoint("v1", 8_000L, playing = false))
        advanceUntilIdle()
        assertEquals(8_000L, library.checkpoints["100" to "v1"]?.positionMs)
        assertFalse(library.checkpoints["100" to "v1"]!!.playWhenReady)

        vm.onAction(DownloadedMediaViewerUiAction.SelectVideo("v2"))
        advanceUntilIdle()
        assertEquals("v2", vm.state.value.mediaId)

        val savedCountBeforeLate = library.saved.size
        vm.onAction(DownloadedMediaViewerUiAction.SaveVideoCheckpoint("v1", 99_000L, playing = true))
        vm.onAction(DownloadedMediaViewerUiAction.ClearVideoCheckpoint("v1"))
        advanceUntilIdle()

        assertEquals(savedCountBeforeLate, library.saved.size)
        assertEquals(8_000L, library.checkpoints["100" to "v1"]?.positionMs)
        assertTrue(library.cleared.isEmpty())

        vm.onAction(DownloadedMediaViewerUiAction.SaveVideoCheckpoint("v2", 30_000L, playing = true))
        advanceUntilIdle()
        assertEquals(30_000L, library.checkpoints["100" to "v2"]?.positionMs)
        assertTrue(library.checkpoints["100" to "v2"]!!.playWhenReady)

        vm.onAction(DownloadedMediaViewerUiAction.ClearVideoCheckpoint("v2"))
        advanceUntilIdle()
        assertEquals(listOf("v2"), library.cleared)
        assertFalse(library.checkpoints.containsKey("100" to "v2"))
    }

    @Test
    fun tallImageDoubleTapScaleFollowsPreferences() = runTest {
        val downloads = FakeDetailDownloadRepository().apply {
            offlinePost = OfflinePostContent(
                post = sampleVideoDetail,
                assets = mapOf("v1" to videoAsset("v1", ArchiveAssetKind.VIDEO_HLS)),
                archivedAt = kotlin.time.Instant.fromEpochMilliseconds(0),
            )
        }
        val preferences = FakePreferencesRepository()
        val vm = DownloadedMediaViewerViewModel(
            downloadRepository = downloads,
            archiveFileSystem = FakeArchiveFileSystem(),
            libraryRepository = RecordingLibraryRepository(),
            preferencesRepository = preferences,
            postId = "100",
            mediaId = "v1",
            isVideo = true,
        )
        advanceUntilIdle()
        assertEquals(2.5f, vm.state.value.tallImageDoubleTapScale)

        preferences.updatePreferences { prefs: AppPreferences -> prefs.copy(tallImageDoubleTapScale = 3.5f) }
        advanceUntilIdle()
        assertEquals(3.5f, vm.state.value.tallImageDoubleTapScale)
    }

    private fun createViewModel(
        downloads: FakeDetailDownloadRepository,
        library: LibraryRepository,
        mediaId: String = "v1",
        isVideo: Boolean = true,
        localPlaybackUriResolver: LocalPlaybackUriResolver? = null,
    ) = DownloadedMediaViewerViewModel(
        downloadRepository = downloads,
        archiveFileSystem = FakeArchiveFileSystem(),
        libraryRepository = library,
        preferencesRepository = FakePreferencesRepository(),
        postId = "100",
        mediaId = mediaId,
        isVideo = isVideo,
        localPlaybackUriResolver = localPlaybackUriResolver,
    )

    private fun videoAsset(mediaId: String, kind: ArchiveAssetKind) = ArchiveAsset(
        mediaId = mediaId,
        kind = kind,
        sourceUrl = "https://example.com/$mediaId",
        relativePath = when (kind) {
            ArchiveAssetKind.VIDEO_MP4 -> "100/videos/$mediaId/video.mp4"
            ArchiveAssetKind.VIDEO_HLS -> "100/videos/$mediaId/index.m3u8"
            ArchiveAssetKind.IMAGE -> "100/images/$mediaId.jpg"
        },
        manifestPath = null,
        bytes = 1L,
        sha256 = "a".repeat(64),
    )

    private class RecordingLibraryRepository : LibraryRepository {
        val checkpoints = mutableMapOf<Pair<String, String>, PlaybackCheckpoint>()
        val saved = mutableListOf<PlaybackCheckpoint>()
        val cleared = mutableListOf<String>()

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
        override fun getReadingAnchorStream(postId: String): Flow<ReadingAnchor?> = flowOf(null)
        override suspend fun getReadingAnchor(postId: String): ReadingAnchor? = null
        override suspend fun saveReadingAnchor(anchor: ReadingAnchor) = Unit
        override suspend fun clearReadingAnchor(postId: String) = Unit

        override suspend fun getPlaybackCheckpoint(postId: String, mediaId: String): PlaybackCheckpoint? =
            checkpoints[postId to mediaId]

        override suspend fun savePlaybackCheckpoint(checkpoint: PlaybackCheckpoint) {
            saved += checkpoint
            checkpoints[checkpoint.postId to checkpoint.mediaId] = checkpoint
        }

        override suspend fun clearPlaybackCheckpoint(postId: String, mediaId: String) {
            cleared += mediaId
            checkpoints.remove(postId to mediaId)
        }
    }
}
