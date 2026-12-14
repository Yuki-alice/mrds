package com.app.mrds.feature.search.presentation

import androidx.lifecycle.viewModelScope
import com.app.mrds.core.domain.ContentRepository
import com.app.mrds.core.domain.PreferencesRepository
import com.app.mrds.core.model.PostSummary
import com.app.mrds.core.mvi.BaseViewModel
import com.app.mrds.core.ui.component.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal class SearchViewModel(
    private val contentRepository: ContentRepository,
    private val preferencesRepository: PreferencesRepository,
    initialQuery: String = "",
) : BaseViewModel<SearchUiAction, SearchUiState, SearchUiEffect>(
    SearchUiState(query = initialQuery),
) {
    private var activeSearchJob: Job? = null
    private var submittedQuery = ""

    init {
        viewModelScope.launch {
            preferencesRepository.getPreferencesStream().collect { prefs ->
                updateState { copy(recentSearches = prefs.recentSearches) }
            }
        }
        viewModelScope.launch {
            val cats = try {
                contentRepository.getCategories()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
            if (cats.isNotEmpty()) {
                updateState { copy(categories = cats) }
            }
        }
        if (initialQuery.isNotBlank()) {
            executeSearch(initialQuery, selectedSlug = null)
        }
    }

    override fun onAction(action: SearchUiAction) {
        when (action) {
            is SearchUiAction.QueryChanged -> updateState { copy(query = action.query) }
            SearchUiAction.SubmitSearch -> executeSearch(
                query = currentState.query,
                selectedSlug = currentState.selectedCategorySlug,
            )
            is SearchUiAction.SelectRecent -> {
                updateState { copy(query = action.query) }
                executeSearch(action.query, selectedSlug = currentState.selectedCategorySlug)
            }
            is SearchUiAction.RemoveRecent -> viewModelScope.launch {
                preferencesRepository.removeRecentSearch(action.query)
            }
            SearchUiAction.ClearRecent -> viewModelScope.launch {
                preferencesRepository.clearRecentSearches()
            }
            is SearchUiAction.SelectCategory -> {
                updateState { copy(selectedCategorySlug = action.slug) }
                if (currentState.query.isNotBlank() || action.slug != null) {
                    executeSearch(currentState.query, selectedSlug = action.slug)
                } else {
                    activeSearchJob?.cancel()
                    updateState {
                        copy(isLoading = false, isLoadingMore = false, hasSearched = false, hasNextPage = false, results = emptyList())
                    }
                }
            }
            SearchUiAction.LoadNextPage -> loadNextPage()
            is SearchUiAction.OpenPost -> sendEffect(
                SearchUiEffect.NavigateToDetail(
                    postId = action.post.id,
                    title = action.post.title,
                    coverUrl = action.post.coverUrl,
                ),
            )
            SearchUiAction.NavigateBack -> sendEffect(SearchUiEffect.Back)
        }
    }

    private fun executeSearch(query: String, selectedSlug: String?) {
        val trimmed = query.trim()
        if (trimmed.isBlank() && selectedSlug.isNullOrBlank()) return
        activeSearchJob?.cancel()
        submittedQuery = trimmed
        activeSearchJob = launchGuarded(
            onStart = {
                updateState {
                    copy(
                        isLoading = true,
                        isLoadingMore = false,
                        hasNextPage = false,
                        hasSearched = true,
                        errorMessage = null,
                    )
                }
            },
            onError = { error ->
                updateState {
                    copy(
                        isLoading = false,
                        errorMessage = error.toUserMessage(),
                    )
                }
            },
        ) {
            if (trimmed.isNotBlank()) {
                preferencesRepository.addRecentSearch(trimmed)
            }
            val page = if (trimmed.isNotBlank()) {
                contentRepository.searchPosts(trimmed, page = 1)
            } else {
                contentRepository.getCategoryPage(requireNotNull(selectedSlug), page = 1)
            }
            val filtered = filterResults(page.items, trimmed, selectedSlug)
            updateState {
                copy(
                    results = filtered,
                    currentPage = page.pagination.current ?: 1,
                    hasNextPage = page.pagination.nextUrl != null,
                    isLoading = false,
                    errorMessage = null,
                )
            }
        }
    }

    private fun filterResults(items: List<PostSummary>, query: String, slug: String?): List<PostSummary> {
        if (slug.isNullOrBlank() || query.isBlank()) return items
        val name = currentState.categories.firstOrNull { it.slug == slug }?.name ?: return items
        return items.filter { post ->
            post.categories.any { it.equals(name, ignoreCase = true) || it.equals(slug, ignoreCase = true) }
        }
    }

    private fun loadNextPage() {
        val snapshot = currentState
        if (snapshot.isLoading || snapshot.isLoadingMore || !snapshot.hasNextPage) return
        val nextPage = snapshot.currentPage + 1
        val trimmed = submittedQuery
        val selectedSlug = snapshot.selectedCategorySlug
        if (trimmed.isBlank() && selectedSlug.isNullOrBlank()) return

        activeSearchJob = launchGuarded(
            onStart = { updateState { copy(isLoadingMore = true) } },
            onError = { error ->
                updateState { copy(isLoadingMore = false) }
                emitError(error)
            },
        ) {
            val page = if (trimmed.isNotBlank()) {
                contentRepository.searchPosts(trimmed, page = nextPage)
            } else {
                contentRepository.getCategoryPage(requireNotNull(selectedSlug), page = nextPage)
            }
            updateState {
                val existing = results.asSequence().map { it.id }.toHashSet()
                copy(
                    results = results + filterResults(page.items, trimmed, selectedSlug).filter { it.id !in existing },
                    currentPage = page.pagination.current ?: nextPage,
                    hasNextPage = page.pagination.nextUrl != null,
                    isLoadingMore = false,
                )
            }
        }
    }
}
