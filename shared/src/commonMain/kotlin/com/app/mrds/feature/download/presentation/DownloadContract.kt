package com.app.mrds.feature.download.presentation

import androidx.compose.runtime.Immutable
import com.app.mrds.core.model.DownloadTask
import com.app.mrds.core.model.DownloadedMediaItem
import com.app.mrds.core.model.OfflineArchive
import com.app.mrds.core.mvi.UiAction
import com.app.mrds.core.mvi.UiEffect
import com.app.mrds.core.mvi.UiState

@Immutable
internal data class DownloadUiState(
    val activeTab: DownloadTopTab = DownloadTopTab.DOWNLOADED,
    val mediaFilter: DownloadedMediaFilter = DownloadedMediaFilter.ALL,
    val sort: DownloadSort = DownloadSort.RECENT,
    val localQuery: String = "",
    /** 全部已下载归档（整帖 + 单项媒体），已按当前搜索词过滤。 */
    val archives: List<OfflineArchive> = emptyList(),
    val videos: List<DownloadedMediaItem> = emptyList(),
    val images: List<DownloadedMediaItem> = emptyList(),
    val activeTasks: List<DownloadTask> = emptyList(),
    val isReconciling: Boolean = false,
    /** 未受搜索词影响的已下载条目数与占用字节数，用于顶栏计数与底部 usage。 */
    val downloadedCount: Int = 0,
    val totalDownloadedBytes: Long = 0L,
) : UiState

internal sealed interface DownloadUiAction : UiAction {
    data class SelectTab(val tab: DownloadTopTab) : DownloadUiAction
    data class SelectFilter(val filter: DownloadedMediaFilter) : DownloadUiAction
    data class SortChanged(val sort: DownloadSort) : DownloadUiAction
    data class QueryChanged(val query: String) : DownloadUiAction
    data class OpenPost(val postId: String, val title: String) : DownloadUiAction
    data class OpenMedia(val postId: String, val mediaId: String, val isVideo: Boolean) : DownloadUiAction
    data class DeleteArchive(val postId: String) : DownloadUiAction
    data class DeleteMediaAsset(val postId: String, val mediaId: String) : DownloadUiAction
    data class RepairMedia(val postId: String, val mediaId: String) : DownloadUiAction
    data class PauseTask(val taskId: String) : DownloadUiAction
    data class ResumeTask(val taskId: String) : DownloadUiAction
    data class RetryTask(val taskId: String) : DownloadUiAction
    data class CancelTask(val taskId: String) : DownloadUiAction
    data class RemoveTask(val taskId: String) : DownloadUiAction
    data object PauseAll : DownloadUiAction
    data object ResumeAll : DownloadUiAction
    data object ReconcileAll : DownloadUiAction
}

internal sealed interface DownloadUiEffect : UiEffect {
    data class NavigateToDetail(val postId: String, val title: String) : DownloadUiEffect
    data class NavigateToMedia(val postId: String, val mediaId: String, val isVideo: Boolean) : DownloadUiEffect
    data class ShowMessage(val message: String) : DownloadUiEffect
}
