package com.app.mrds.feature.detail.presentation

import com.app.mrds.core.mvi.UiAction
import com.app.mrds.core.mvi.UiEffect
import com.app.mrds.core.mvi.UiState

/** 离线查看器里的一张本地图片（相对归档的绝对路径 + 原 mediaId）。 */
internal data class DownloadedViewerImage(
    val mediaId: String,
    val absolutePath: String,
)

internal data class DownloadedMediaViewerUiState(
    val postId: String,
    val mediaId: String,
    val isVideo: Boolean,
    val title: String = "",
    val absolutePath: String? = null,
    /** 同一归档里可按 1 / N 翻页的全部图片；从下载中心「查看图片」进入时用它铺缩略图。 */
    val images: List<DownloadedViewerImage> = emptyList(),
    val initialIndex: Int = 0,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
) : UiState

internal sealed interface DownloadedMediaViewerUiAction : UiAction {
    data object Retry : DownloadedMediaViewerUiAction
}

internal sealed interface DownloadedMediaViewerUiEffect : UiEffect
