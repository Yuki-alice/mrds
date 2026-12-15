package com.app.mrds.feature.download

import com.app.mrds.feature.download.presentation.DownloadUiAction
import com.app.mrds.feature.download.presentation.DownloadUiEffect
import com.app.mrds.feature.download.presentation.DownloadViewModel
import com.app.mrds.feature.feed.FakeFeedDownloadRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class DownloadViewModelTest {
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
    fun openMediaEmitsNavigateToMediaEffect() = runTest {
        val vm = DownloadViewModel(FakeFeedDownloadRepository())
        val effects = mutableListOf<DownloadUiEffect>()
        val job = launch { vm.effect.collect { effects += it } }

        vm.onAction(DownloadUiAction.OpenMedia(postId = "p1", mediaId = "m1", isVideo = true))
        advanceUntilIdle()

        val expected: List<DownloadUiEffect> = listOf(DownloadUiEffect.NavigateToMedia("p1", "m1", true))
        assertEquals<List<DownloadUiEffect>>(expected, effects)
        job.cancel()
    }
}
