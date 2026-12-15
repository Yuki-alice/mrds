package com.app.mrds.feature.detail.presentation

import com.app.mrds.core.model.ArchiveAsset
import com.app.mrds.core.model.ArchiveAssetKind
import com.app.mrds.core.model.OfflinePostContent
import com.app.mrds.feature.detail.FakeArchiveFileSystem
import com.app.mrds.feature.detail.FakeDetailDownloadRepository
import com.app.mrds.feature.detail.sampleVideoDetail
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
        val downloads = FakeDetailDownloadRepository().apply {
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
        val vm = DownloadedMediaViewerViewModel(
            downloadRepository = downloads,
            archiveFileSystem = FakeArchiveFileSystem(),
            postId = "100",
            mediaId = "v1",
            isVideo = true,
        )
        advanceUntilIdle()

        val state = vm.state.value
        assertFalse(state.isLoading)
        assertEquals("视频测试帖", state.title)
        assertEquals("C:/archives/100/videos/v1/index.m3u8", state.absolutePath)
        assertTrue(state.isVideo)
    }

    @Test
    fun missingAssetShowsError() = runTest {
        val vm = DownloadedMediaViewerViewModel(
            downloadRepository = FakeDetailDownloadRepository(),
            archiveFileSystem = FakeArchiveFileSystem(),
            postId = "100",
            mediaId = "missing",
            isVideo = false,
        )
        advanceUntilIdle()

        assertFalse(vm.state.value.isLoading)
        assertEquals("找不到该本地媒体文件", vm.state.value.errorMessage)
    }
}
