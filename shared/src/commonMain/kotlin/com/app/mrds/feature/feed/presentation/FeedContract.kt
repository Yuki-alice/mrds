package com.app.mrds.feature.feed.presentation

import com.app.mrds.core.model.Category
import com.app.mrds.core.model.FeedCardMode
import com.app.mrds.core.model.PostSummary
import com.app.mrds.core.mvi.UiAction
import com.app.mrds.core.mvi.UiEffect
import com.app.mrds.core.mvi.UiState

internal data class FeedUiState(
    val items: List<PostSummary> = emptyList(),
    val categories: List<Category> = emptyList(),
    val selectedCategorySlug: String? = null,
    val cardMode: FeedCardMode = FeedCardMode.COMPACT,
    val isInitialLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val currentPage: Int = 1,
    val hasNextPage: Boolean = false,
    val isOffline: Boolean = false,
    val archivedCount: Int = 0,
    val blockingErrorMessage: String? = null,
    val loadMoreErrorMessage: String? = null,
    val readPostIds: Set<String> = emptySet(),
) : UiState

internal sealed interface FeedUiAction : UiAction {
    data object Refresh : FeedUiAction
    data object LoadNextPage : FeedUiAction
    data class SelectCategory(val slug: String?) : FeedUiAction
    data object ToggleCardMode : FeedUiAction
    data object ClickSearch : FeedUiAction
    data class OpenPost(val post: PostSummary) : FeedUiAction
    data object OpenDownloads : FeedUiAction
}

internal sealed interface FeedUiEffect : UiEffect {
    data object NavigateToSearch : FeedUiEffect
    data class NavigateToDetail(
        val postId: String,
        val title: String,
        val coverUrl: String?,
    ) : FeedUiEffect

    data object NavigateToDownloads : FeedUiEffect
}
