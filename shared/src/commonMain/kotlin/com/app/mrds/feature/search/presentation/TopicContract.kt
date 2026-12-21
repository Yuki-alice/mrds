package com.app.mrds.feature.search.presentation

import com.app.mrds.core.model.Category
import com.app.mrds.core.model.PostSummary
import com.app.mrds.core.mvi.UiAction
import com.app.mrds.core.mvi.UiEffect
import com.app.mrds.core.mvi.UiState

internal data class TopicUiState(
    val items: List<PostSummary> = emptyList(),
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val currentPage: Int = 1,
    val hasNextPage: Boolean = false,
    val errorMessage: String? = null,
    /** 频道页（TopicKind.CATEGORY）的频道目录，用于顶部频道筛选。 */
    val categories: List<Category> = emptyList(),
    val selectedSlug: String? = null,
) : UiState

internal sealed interface TopicUiAction : UiAction {
    data object Refresh : TopicUiAction
    data object Next : TopicUiAction
    data class SelectCategory(val slug: String) : TopicUiAction
}

internal sealed interface TopicUiEffect : UiEffect
