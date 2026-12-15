package com.app.mrds.feature.detail.presentation

import com.app.mrds.core.mvi.UiAction
import com.app.mrds.core.mvi.UiEffect
import com.app.mrds.core.mvi.UiState

internal data class DownloadedMediaViewerUiState(
    val postId: String,
    val mediaId: String,
    val isVideo: Boolean,
    val title: String = "",
    val absolutePath: String? = null,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
) : UiState

internal sealed interface DownloadedMediaViewerUiAction : UiAction {
    data object Retry : DownloadedMediaViewerUiAction
}

internal sealed interface DownloadedMediaViewerUiEffect : UiEffect
