package com.app.mrds.feature.profile.presentation

import com.app.mrds.core.model.LibraryPost
import com.app.mrds.core.mvi.UiAction
import com.app.mrds.core.mvi.UiEffect
import com.app.mrds.core.mvi.UiState

internal data class ProfileUiState(
    val recentHistory: List<LibraryPost> = emptyList(),
    val favoriteCount: Int = 0,
    val watchLaterCount: Int = 0,
    val historyCount: Int = 0,
) : UiState

internal sealed interface ProfileUiAction : UiAction {
    data object OpenFavorites : ProfileUiAction
    data object OpenWatchLater : ProfileUiAction
    data object OpenHistory : ProfileUiAction
    data object OpenSettings : ProfileUiAction
    data class OpenPost(val post: LibraryPost) : ProfileUiAction
}

internal sealed interface ProfileUiEffect : UiEffect {
    data object NavigateToFavorites : ProfileUiEffect
    data object NavigateToWatchLater : ProfileUiEffect
    data object NavigateToHistory : ProfileUiEffect
    data object NavigateToSettings : ProfileUiEffect
    data class NavigateToDetail(
        val postId: String,
        val title: String,
        val coverUrl: String?,
    ) : ProfileUiEffect
}
