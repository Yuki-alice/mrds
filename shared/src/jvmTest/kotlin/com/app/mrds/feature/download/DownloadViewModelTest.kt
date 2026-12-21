package com.app.mrds.feature.download

import com.app.mrds.core.domain.DownloadRepository
import com.app.mrds.core.error.AppError
import com.app.mrds.core.model.ArchiveIntegrity
import com.app.mrds.core.model.OfflineArchive
import com.app.mrds.feature.download.presentation.DownloadUiAction
import com.app.mrds.feature.download.presentation.DownloadUiEffect
import com.app.mrds.feature.download.presentation.DownloadViewModel
import com.app.mrds.feature.feed.FakeFeedDownloadRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.time.Instant
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class DownloadViewModelTest {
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
    fun openMediaEmitsNavigateToMediaEffect() = runTest(testScheduler) {
        val vm = DownloadViewModel(FakeFeedDownloadRepository())
        val effects = mutableListOf<DownloadUiEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.effect.toList(effects) }

        vm.onAction(DownloadUiAction.OpenMedia(postId = "p1", mediaId = "m1", isVideo = true))
        advanceUntilIdle()

        val expected: List<DownloadUiEffect> = listOf(DownloadUiEffect.NavigateToMedia("p1", "m1", true))
        assertEquals<List<DownloadUiEffect>>(expected, effects)
    }

    @Test
    fun repairMediaPassesIdentityWithoutFreshSourceAndEmitsOneSuccess() = runTest(testScheduler) {
        val repository = RecordingDownloadRepository()
        val vm = DownloadViewModel(repository)
        val effects = mutableListOf<DownloadUiEffect>()
        val errors = mutableListOf<AppError>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.effect.toList(effects) }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.errors.toList(errors) }

        vm.onAction(DownloadUiAction.RepairMedia(postId = "p1", mediaId = "m1"))
        advanceUntilIdle()

        assertEquals(listOf(RepairCall("p1", "m1", null)), repository.repairCalls)
        assertEquals<List<DownloadUiEffect>>(listOf(DownloadUiEffect.ShowMessage("该媒体已修复")), effects)
        assertEquals<List<AppError>>(emptyList(), errors)
    }

    @Test
    fun repairMediaFailureEmitsErrorWithoutSuccessMessage() = runTest(testScheduler) {
        val repository = RecordingDownloadRepository().apply {
            repairFailure = IllegalStateException("repair failed")
        }
        val vm = DownloadViewModel(repository)
        val effects = mutableListOf<DownloadUiEffect>()
        val errors = mutableListOf<AppError>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.effect.toList(effects) }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.errors.toList(errors) }

        vm.onAction(DownloadUiAction.RepairMedia(postId = "p2", mediaId = "m2"))
        advanceUntilIdle()

        assertEquals(listOf(RepairCall("p2", "m2", null)), repository.repairCalls)
        assertEquals<List<DownloadUiEffect>>(emptyList(), effects)
        assertEquals(1, errors.size)
    }

    private data class RepairCall(val postId: String, val mediaId: String, val freshSourceUrl: String?)

    private class RecordingDownloadRepository : DownloadRepository by FakeFeedDownloadRepository() {
        val repairCalls = mutableListOf<RepairCall>()
        var repairFailure: Throwable? = null

        override suspend fun repairAsset(postId: String, mediaId: String, freshSourceUrl: String?): OfflineArchive {
            repairCalls += RepairCall(postId, mediaId, freshSourceUrl)
            repairFailure?.let { throw it }
            return OfflineArchive(
                postId = postId,
                schemaVersion = 1,
                manifestPath = "$postId/post.json",
                integrity = ArchiveIntegrity.COMPLETE,
                totalBytes = 0,
                imageCount = 1,
                videoCount = 0,
                title = "已修复媒体",
                author = null,
                tags = emptyList(),
                bodyText = "",
                archivedAt = Instant.fromEpochSeconds(0),
                updatedAt = Instant.fromEpochSeconds(0),
                isFullPost = false,
            )
        }
    }
}
