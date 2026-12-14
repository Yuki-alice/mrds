package com.app.mrds.feature.search.presentation

import com.app.mrds.core.model.Category
import com.app.mrds.core.model.PostSummary
import com.app.mrds.core.mvi.UiAction
import com.app.mrds.core.mvi.UiEffect
import com.app.mrds.core.mvi.UiState

internal data class SearchUiState(
    val query: String = "",
    val selectedCategorySlug: String? = null,
    val categories: List<Category> = emptyList(),
    val recentSearches: List<String> = emptyList(),
    val results: List<PostSummary> = emptyList(),
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasSearched: Boolean = false,
    val currentPage: Int = 1,
    val hasNextPage: Boolean = false,
    val errorMessage: String? = null,
) : UiState

internal sealed interface SearchUiAction : UiAction {
    data class QueryChanged(val query: String) : SearchUiAction
    data object SubmitSearch : SearchUiAction
    data class SelectRecent(val query: String) : SearchUiAction
    data class RemoveRecent(val query: String) : SearchUiAction
    data object ClearRecent : SearchUiAction
    data class SelectCategory(val slug: String?) : SearchUiAction
    data object LoadNextPage : SearchUiAction
    data class OpenPost(val post: PostSummary) : SearchUiAction
    data object NavigateBack : SearchUiAction
}

internal sealed interface SearchUiEffect : UiEffect {
    data object Back : SearchUiEffect
    data class NavigateToDetail(
        val postId: String,
        val title: String,
        val coverUrl: String?,
    ) : SearchUiEffect
}
