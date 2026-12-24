package com.app.mrds.feature.detail.presentation

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import com.app.mrds.core.SemanticsQuery
import com.app.mrds.core.model.DownloadKind
import com.app.mrds.core.model.DownloadState
import com.app.mrds.core.model.DownloadTask
import com.app.mrds.core.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ReaderActionLayoutTest {
    @Test
    fun readingProgressHandlesEmptyAndUsesPixelAverageInsteadOfItemCount() {
        assertEquals(0.02f, estimateReadingProgress(0, 0, 0, emptyList()), 0.0001f)
        assertEquals(0.02f, estimateReadingProgress(1, 0, 500, listOf(2000)), 0.0001f)
        assertEquals(0.02f, estimateReadingProgress(10, 0, 100, emptyList()), 0.0001f)
        assertEquals(0.02f, estimateReadingProgress(10, -3, -40, listOf(0, 0)), 0.0001f)

        // Two visible 2000px images mean 2.5 items are only 5,000 / 20,000 = 0.25 of the average estimate.
        val tallItems = estimateReadingProgress(
            totalItems = 10,
            firstIndex = 2,
            firstOffsetPx = 1000,
            visibleItemSizes = listOf(2000, 2000),
        )
        val shortItems = estimateReadingProgress(
            totalItems = 10,
            firstIndex = 2,
            firstOffsetPx = 1000,
            visibleItemSizes = listOf(200, 200),
        )
        assertEquals(0.25f, tallItems, 0.0001f)
        assertTrue(tallItems < shortItems)
        assertEquals(1f, estimateReadingProgress(5, 20, 5000, listOf(400)), 0.0001f)
        assertTrue(estimateReadingProgress(100, 0, 0, listOf(100)) >= 0.02f)
    }

    @Test
    fun downloadVisualStateMapsFullPostCompletionAndActiveRuns() {
        assertEquals(ReaderDownloadVisualState.IDLE, readerDownloadVisualState(emptyList()))
        assertEquals(
            ReaderDownloadVisualState.IDLE,
            readerDownloadVisualState(listOf(task("img-1", DownloadKind.IMAGE, DownloadState.COMPLETED))),
            "Completed individual images must not claim the whole post is downloaded",
        )
        assertEquals(
            ReaderDownloadVisualState.COMPLETED,
            readerDownloadVisualState(listOf(task("post-1", DownloadKind.POST, DownloadState.COMPLETED))),
        )
        assertEquals(
            ReaderDownloadVisualState.ACTIVE,
            readerDownloadVisualState(
                listOf(
                    task("post-1", DownloadKind.POST, DownloadState.COMPLETED),
                    task("video-child", DownloadKind.VIDEO_MP4, DownloadState.RUNNING, parentTaskId = "post-1"),
                ),
            ),
        )
        assertEquals(
            ReaderDownloadVisualState.ACTIVE,
            readerDownloadVisualState(listOf(task("q", DownloadKind.POST, DownloadState.QUEUED))),
        )
    }

    @Test
    fun readerLayoutConstantsMatchClearanceAndColumnSpec() {
        assertEquals(112.dp, ReaderToolbarClearance)
        assertEquals(640, DetailUiState().maxLineWidthDp)
        assertTrue(DetailUiState().tallImageDoubleTapScale in 1.5f..4.0f)
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun compactToolbarHasNoDuplicateBackAndTopBarHasNoDuplicateComment() = runBlocking {
        val actions = mutableListOf<DetailUiAction>()
        withContext(Dispatchers.Main) {
            val scene = ImageComposeScene(320, 360, coroutineContext = Dispatchers.Main) {
                AppTheme(dynamicColor = false) {
                    Column {
                        DetailReadBar(
                            state = DetailUiState(),
                            isCompact = true,
                            isFocus = false,
                            deep = false,
                            showCommentAction = true,
                            onAction = { actions.add(it) },
                        )
                        FloatingReaderToolbar(
                            state = DetailUiState(),
                            isCompact = true,
                            onAction = { actions.add(it) },
                        )
                    }
                }
            }
            try {
                var root: SemanticsNode? = null
                repeat(10) { frame ->
                    scene.render((frame + 1) * 100_000_000L).close()
                    root = scene.semanticsOwners.firstOrNull()?.rootSemanticsNode
                    val candidate = root
                    if (candidate != null && SemanticsQuery.findByDesc(candidate, "下载整帖") != null) return@repeat
                    delay(20)
                }
                val currentRoot = assertNotNull(root)
                assertEquals(1, countDesc(currentRoot, "返回"), "Back must appear only once in the read bar, not again in the toolbar")
                val favoriteNode = assertNotNull(SemanticsQuery.findByDesc(currentRoot, "收藏"))
                assertEquals(ToggleableState.Off, toggleStateOf(favoriteNode))
                assertNotNull(SemanticsQuery.findByDesc(currentRoot, "评论"))
                assertNotNull(SemanticsQuery.findByDesc(currentRoot, "阅读样式"))
                assertNotNull(SemanticsQuery.findByDesc(currentRoot, "更多操作"))
                val trailingDownload = assertNotNull(
                    SemanticsQuery.findByDesc(currentRoot, "选择下载内容：下载整帖")
                        ?: SemanticsQuery.findByDesc(currentRoot, "选择下载内容"),
                )
                assertTrue(
                    trailingDownload.boundsInRoot.left >= 0f && trailingDownload.boundsInRoot.right <= 320f,
                    "Compact toolbar overflows 320dp: ${trailingDownload.boundsInRoot}",
                )
                assertTrue(SemanticsQuery.click(SemanticsQuery.findByDesc(currentRoot, "收藏")!!))
                assertTrue(DetailUiAction.ToggleFavorite in actions)
                assertFalse(actions.contains(DetailUiAction.NavigateBack))
            } finally {
                scene.close()
            }
        }
    }

    private fun countDesc(node: SemanticsNode, desc: String): Int {
        val own = if (SemanticsProperties.ContentDescription in node.config &&
            node.config[SemanticsProperties.ContentDescription].any { it == desc }
        ) 1 else 0
        return own + node.children.sumOf { countDesc(it, desc) }
    }

    private fun toggleStateOf(node: SemanticsNode): ToggleableState? {
        var current: SemanticsNode? = node
        while (current != null) {
            if (SemanticsProperties.ToggleableState in current.config) {
                return current.config[SemanticsProperties.ToggleableState]
            }
            current = current.parent
        }
        return null
    }

    private fun task(
        id: String,
        kind: DownloadKind,
        state: DownloadState,
        parentTaskId: String? = null,
    ): DownloadTask = DownloadTask(
        taskId = id,
        parentTaskId = parentTaskId,
        postId = "post-1",
        mediaId = if (kind == DownloadKind.POST) null else id,
        kind = kind,
        title = "任务 $id",
        sourceUrl = null,
        relativePath = null,
        state = state,
        bytesDownloaded = 0L,
        totalBytes = null,
        stopReason = 0,
        failureReason = null,
        createdAt = kotlin.time.Instant.fromEpochMilliseconds(0L),
        updatedAt = kotlin.time.Instant.fromEpochMilliseconds(0L),
    )
}
