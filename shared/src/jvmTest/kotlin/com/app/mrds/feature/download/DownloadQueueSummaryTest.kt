package com.app.mrds.feature.download

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.semantics.SemanticsNode
import com.app.mrds.core.SemanticsQuery
import com.app.mrds.core.model.DownloadKind
import com.app.mrds.core.model.DownloadState
import com.app.mrds.core.model.DownloadTask
import com.app.mrds.core.ui.theme.AppTheme
import com.app.mrds.feature.download.presentation.DownloadTaskRow
import com.app.mrds.feature.download.presentation.DownloadUiAction
import com.app.mrds.feature.download.presentation.summarizeDownloadTasks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

class DownloadQueueSummaryTest {
    private fun task(id: String, state: DownloadState, failure: String? = null) = DownloadTask(
        taskId = id,
        parentTaskId = null,
        postId = "post-$id",
        mediaId = null,
        kind = DownloadKind.POST,
        title = "任务 $id",
        sourceUrl = null,
        relativePath = null,
        state = state,
        bytesDownloaded = 100L,
        totalBytes = 1000L,
        stopReason = 0,
        failureReason = failure,
        createdAt = Instant.fromEpochMilliseconds(1_000L),
        updatedAt = Instant.fromEpochMilliseconds(2_000L),
    )

    @Test
    fun summarizeDownloadTasksSeparatesTransfersPausesFailuresAndCancelled() {
        val tasks = listOf(
            task("r", DownloadState.RUNNING),
            task("q", DownloadState.QUEUED),
            task("p1", DownloadState.PAUSED),
            task("p2", DownloadState.PAUSED),
            task("f", DownloadState.FAILED, "网络超时"),
            task("c", DownloadState.CANCELLED),
            task("done", DownloadState.COMPLETED),
        )
        val summary = summarizeDownloadTasks(tasks)
        assertEquals(2, summary.activeTransfers)
        assertEquals(2, summary.paused)
        assertEquals(1, summary.failed)
        assertEquals(1, summary.cancelled)
        assertEquals(tasks.size - 1, summary.activeTransfers + summary.paused + summary.failed + summary.cancelled)

        val empty = summarizeDownloadTasks(emptyList())
        assertEquals(0, empty.activeTransfers + empty.paused + empty.failed + empty.cancelled)
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun failedRowShowsReasonAndDispatchesRetryButton() = runBlocking {
        val actions = mutableListOf<DownloadUiAction>()
        withContext(Dispatchers.Main) {
            val scene = ImageComposeScene(400, 320, coroutineContext = Dispatchers.Main) {
                AppTheme(dynamicColor = false) {
                    Column {
                        DownloadTaskRow(
                            task = task("f", DownloadState.FAILED, "存储空间不足，无法写入文件"),
                            compact = true,
                            selected = false,
                            coverPath = null,
                            thumbnail = {},
                            onClick = {},
                            onAction = { actions.add(it) },
                        )
                    }
                }
            }
            try {
                var root: SemanticsNode? = null
                for (frame in 0 until 10) {
                    scene.render((frame + 1) * 100_000_000L).close()
                    val candidate = scene.semanticsOwners.firstOrNull()?.rootSemanticsNode
                    if (candidate != null && SemanticsQuery.findByText(candidate, "存储空间不足，无法写入文件") != null) {
                        root = candidate
                    }
                    if (root != null) break
                    delay(30)
                }
                val currentRoot = checkNotNull(root) { "Failed row did not render failure reason" }
                val retryNode = checkNotNull(SemanticsQuery.findByText(currentRoot, "重试"))
                assertTrue(SemanticsQuery.click(retryNode))
                assertEquals(DownloadUiAction.RetryTask("f"), actions.lastOrNull())
            } finally {
                scene.close()
            }
        }
    }
}
