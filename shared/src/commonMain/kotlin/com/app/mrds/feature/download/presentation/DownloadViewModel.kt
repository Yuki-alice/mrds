package com.app.mrds.feature.download.presentation

import androidx.lifecycle.viewModelScope
import com.app.mrds.core.domain.DownloadRepository
import com.app.mrds.core.model.ArchiveTypeFilter
import com.app.mrds.core.model.DownloadState
import com.app.mrds.core.mvi.BaseViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
internal class DownloadViewModel(
    private val downloadRepository: DownloadRepository,
) : BaseViewModel<DownloadUiAction, DownloadUiState, DownloadUiEffect>(DownloadUiState()) {

    private val queryFlow = MutableStateFlow("")

    init {
        viewModelScope.launch {
            queryFlow.flatMapLatest { q ->
                // 全部已下载归档（整帖与单项媒体）：类型筛选在 UI 侧按条目类型完成。
                downloadRepository.searchArchivesStream(q, ArchiveTypeFilter.ALL)
            }.collect { items ->
                updateState { copy(archives = items) }
            }
        }
        viewModelScope.launch {
            downloadRepository.getArchivesStream().collect { items ->
                updateState {
                    copy(
                        downloadedCount = items.size,
                        totalDownloadedBytes = items.sumOf { it.totalBytes },
                    )
                }
            }
        }
        viewModelScope.launch {
            queryFlow.flatMapLatest { q ->
                downloadRepository.getDownloadedVideosStream(q)
            }.collect { items ->
                updateState { copy(videos = items) }
            }
        }
        viewModelScope.launch {
            queryFlow.flatMapLatest { q ->
                downloadRepository.getDownloadedImagesStream(q)
            }.collect { items ->
                updateState { copy(images = items) }
            }
        }
        viewModelScope.launch {
            downloadRepository.getTasksStream().collect { tasks ->
                val ongoing = tasks.filter { task ->
                    task.parentTaskId == null && task.state != DownloadState.COMPLETED
                }
                updateState { copy(activeTasks = ongoing) }
            }
        }
    }

    override fun onAction(action: DownloadUiAction) {
        when (action) {
            is DownloadUiAction.SelectTab -> updateState { copy(activeTab = action.tab) }
            is DownloadUiAction.SelectFilter -> updateState { copy(mediaFilter = action.filter) }
            is DownloadUiAction.SortChanged -> updateState { copy(sort = action.sort) }
            is DownloadUiAction.QueryChanged -> {
                updateState { copy(localQuery = action.query) }
                queryFlow.value = action.query
            }
            is DownloadUiAction.OpenPost -> sendEffect(
                DownloadUiEffect.NavigateToDetail(action.postId, action.title),
            )
            is DownloadUiAction.OpenMedia -> sendEffect(
                DownloadUiEffect.NavigateToMedia(action.postId, action.mediaId, action.isVideo),
            )
            is DownloadUiAction.DeleteArchive -> launchGuarded(onError = ::emitError) {
                downloadRepository.deleteArchive(action.postId)
                sendEffect(DownloadUiEffect.ShowMessage("已删除整帖归档"))
            }
            is DownloadUiAction.DeleteMediaAsset -> launchGuarded(onError = ::emitError) {
                downloadRepository.deleteMediaAsset(action.postId, action.mediaId)
                sendEffect(DownloadUiEffect.ShowMessage("已删除本地媒体文件"))
            }
            is DownloadUiAction.RepairMedia -> launchGuarded(onError = ::emitError) {
                downloadRepository.repairAsset(action.postId, action.mediaId)
                sendEffect(DownloadUiEffect.ShowMessage("该媒体已修复"))
            }
            is DownloadUiAction.PauseTask -> launchGuarded(onError = ::emitError) {
                downloadRepository.pauseTask(action.taskId)
            }
            is DownloadUiAction.ResumeTask -> launchGuarded(onError = ::emitError) {
                downloadRepository.resumeTask(action.taskId)
            }
            is DownloadUiAction.RetryTask -> launchGuarded(onError = ::emitError) {
                downloadRepository.retryTask(action.taskId)
            }
            is DownloadUiAction.CancelTask -> launchGuarded(onError = ::emitError) {
                downloadRepository.cancelTask(action.taskId)
            }
            is DownloadUiAction.RemoveTask -> launchGuarded(onError = ::emitError) {
                downloadRepository.removeTask(action.taskId)
            }
            DownloadUiAction.PauseAll -> launchGuarded(onError = ::emitError) {
                downloadRepository.pauseAll()
            }
            DownloadUiAction.ResumeAll -> launchGuarded(onError = ::emitError) {
                downloadRepository.resumeAll()
            }
            DownloadUiAction.ReconcileAll -> launchGuarded(
                onStart = { updateState { copy(isReconciling = true) } },
                onError = {
                    updateState { copy(isReconciling = false) }
                    emitError(it)
                },
                onComplete = { updateState { copy(isReconciling = false) } },
            ) {
                val report = downloadRepository.reconcileArchives()
                val issues = report.missingPostIds.size + report.needsRepairPostIds.size
                sendEffect(
                    DownloadUiEffect.ShowMessage(
                        "校验完成：共 ${report.checkedCount} 项，正常 ${report.completeCount} 项，异常 $issues 项",
                    ),
                )
            }
        }
    }
}
