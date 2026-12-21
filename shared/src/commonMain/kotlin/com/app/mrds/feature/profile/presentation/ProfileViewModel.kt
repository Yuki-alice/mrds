package com.app.mrds.feature.profile.presentation

import androidx.lifecycle.viewModelScope
import com.app.mrds.core.domain.LibraryRepository
import com.app.mrds.core.mvi.BaseViewModel
import kotlinx.coroutines.launch

internal class ProfileViewModel(
    libraryRepository: LibraryRepository,
) : BaseViewModel<ProfileUiAction, ProfileUiState, ProfileUiEffect>(ProfileUiState()) {

    init {
        viewModelScope.launch {
            libraryRepository.getHistoryStream().collect { items ->
                updateState { copy(history = items) }
            }
        }
        viewModelScope.launch {
            libraryRepository.getFavoritesStream().collect { items ->
                updateState { copy(favorites = items) }
            }
        }
        viewModelScope.launch {
            libraryRepository.getWatchLaterStream().collect { items ->
                updateState { copy(watchLater = items) }
            }
        }
    }

    override fun onAction(action: ProfileUiAction) {
        when (action) {
            is ProfileUiAction.SelectShelf -> updateState { copy(selectedShelf = action.shelf) }
            ProfileUiAction.OpenFavorites -> sendEffect(ProfileUiEffect.NavigateToFavorites)
            ProfileUiAction.OpenWatchLater -> sendEffect(ProfileUiEffect.NavigateToWatchLater)
            ProfileUiAction.OpenHistory -> sendEffect(ProfileUiEffect.NavigateToHistory)
            ProfileUiAction.OpenSettings -> sendEffect(ProfileUiEffect.NavigateToSettings)
            ProfileUiAction.OpenDownloads -> sendEffect(ProfileUiEffect.NavigateToDownloads)
            is ProfileUiAction.OpenPost -> sendEffect(
                ProfileUiEffect.NavigateToDetail(
                    postId = action.post.postId,
                    title = action.post.title,
                    coverUrl = action.post.coverUrl,
                ),
            )
        }
    }
}
