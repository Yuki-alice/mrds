package com.app.mrds.feature.detail.presentation

import com.app.mrds.core.mvi.UiAction
import com.app.mrds.core.mvi.UiEffect
import com.app.mrds.core.mvi.UiState
import com.app.mrds.feature.detail.presentation.model.DownloadedViewerImage
import com.app.mrds.feature.detail.presentation.model.DownloadedViewerVideo

internal data class DownloadedMediaViewerUiState(
    val postId: String,
    val mediaId: String,
    val isVideo: Boolean,
    val title: String = "",
    val absolutePath: String? = null,
    /** 同一归档里可按 1 / N 翻页的全部图片；从下载中心「查看图片」进入时用它铺缩略图。 */
    val images: List<DownloadedViewerImage> = emptyList(),
    val initialIndex: Int = 0,
    /** 同一归档里可切换的全部本地视频（按正文 block 顺序）。 */
    val videos: List<DownloadedViewerVideo> = emptyList(),
    val videoStartPositionMs: Long = 0L,
    val tallImageDoubleTapScale: Float = 2.5f,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
) : UiState

internal sealed interface DownloadedMediaViewerUiAction : UiAction {
    data object Retry : DownloadedMediaViewerUiAction
    data class SelectVideo(val mediaId: String) : DownloadedMediaViewerUiAction
    data class SaveVideoCheckpoint(
        val mediaId: String,
        val positionMs: Long,
        val playing: Boolean,
    ) : DownloadedMediaViewerUiAction
    data class ClearVideoCheckpoint(val mediaId: String) : DownloadedMediaViewerUiAction
}

internal sealed interface DownloadedMediaViewerUiEffect : UiEffect
