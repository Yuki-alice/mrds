package com.app.mrds.feature.search.presentation

import androidx.lifecycle.viewModelScope
import com.app.mrds.core.domain.ContentRepository
import com.app.mrds.core.model.PostPage
import com.app.mrds.core.model.PostSummary
import com.app.mrds.core.model.TopicKind
import com.app.mrds.core.mvi.BaseViewModel
import com.app.mrds.core.ui.component.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal class TopicListViewModel(
    private val contentRepository: ContentRepository,
    private val kind: TopicKind,
    private val slug: String,
) : BaseViewModel<TopicUiAction, TopicUiState, TopicUiEffect>(TopicUiState(selectedSlug = slug)) {
    init {
        if (kind == TopicKind.CATEGORY) {
            viewModelScope.launch {
                val cats = try {
                    contentRepository.getCategories()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emptyList()
                }
                if (cats.isNotEmpty()) updateState { copy(categories = cats) }
            }
        }
        fetch(1)
    }

    override fun onAction(action: TopicUiAction) {
        if (currentState.isLoading || currentState.isLoadingMore) return
        when (action) {
            TopicUiAction.Refresh -> fetch(1, force = true)
            TopicUiAction.Next -> if (currentState.hasNextPage) fetch(currentState.currentPage + 1)
            is TopicUiAction.SelectCategory -> if (action.slug != currentState.selectedSlug) {
                updateState { copy(selectedSlug = action.slug) }
                fetch(1)
            }
        }
    }

    private fun fetch(page: Int, force: Boolean = false) {
        updateState { copy(isLoading = page == 1, isLoadingMore = page > 1, errorMessage = null) }
        launchGuarded(
            onError = { error ->
                updateState { copy(isLoading = false, isLoadingMore = false, errorMessage = error.toUserMessage()) }
                if (page > 1) emitError(error)
            },
        ) {
            val result = load(page, force)
            updateState {
                copy(
                    items = if (page == 1) result.items else (items + result.items).distinctBy { it.id },
                    currentPage = result.pagination.current ?: page,
                    hasNextPage = result.pagination.nextUrl != null,
                    isLoading = false,
                    isLoadingMore = false,
                )
            }
        }
    }

    private suspend fun load(page: Int, force: Boolean): PostPage = when (kind) {
        TopicKind.CATEGORY -> contentRepository.getCategoryPage(currentState.selectedSlug ?: slug, page, force)
        TopicKind.TAG -> contentRepository.getTagPage(slug, page, force)
        TopicKind.AUTHOR -> contentRepository.getAuthorPage(slug, page, force)
        TopicKind.ARCHIVE -> {
            val archivePage = contentRepository.getArchiveIndexPage(page, force)
            PostPage(
                items = archivePage.groups.flatMap { group ->
                    group.items.map { item ->
                        PostSummary(
                            id = item.id,
                            url = item.url,
                            title = item.title,
                            author = null,
                            publishedAt = null,
                            publishedLabel = item.dateLabel ?: group.label,
                            categories = emptyList(),
                            coverUrl = null,
                            hot = false,
                        )
                    }
                },
                pagination = archivePage.pagination,
            )
        }
    }
}
