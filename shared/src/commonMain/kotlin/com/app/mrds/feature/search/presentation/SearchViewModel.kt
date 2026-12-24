package com.app.mrds.feature.search.presentation

import androidx.lifecycle.viewModelScope
import com.app.mrds.core.domain.ContentRepository
import com.app.mrds.core.domain.PreferencesRepository
import com.app.mrds.core.model.PostPage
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
    private var searchGeneration = 0L

    private companion object {
        const val MAX_INITIAL_COMBINED_PAGES = 8
        const val MAX_LOAD_MORE_PAGES = 5
    }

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
                    searchGeneration++
                    activeSearchJob?.cancel()
                    submittedQuery = ""
                    updateState {
                        copy(
                            isLoading = false,
                            isLoadingMore = false,
                            hasSearched = false,
                            currentPage = 1,
                            hasNextPage = false,
                            errorMessage = null,
                            results = emptyList(),
                        )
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
        val token = ++searchGeneration
        activeSearchJob?.cancel()
        submittedQuery = trimmed
        val categoryName = selectedSlug?.let { slug ->
            currentState.categories.firstOrNull { it.slug == slug }?.name
        }
        val combinedFilter = trimmed.isNotBlank() && !selectedSlug.isNullOrBlank()
        activeSearchJob = launchGuarded(
            onStart = {
                if (token == searchGeneration) {
                    updateState {
                        copy(
                            isLoading = true,
                            isLoadingMore = false,
                            hasNextPage = false,
                            hasSearched = true,
                            errorMessage = null,
                        )
                    }
                }
            },
            onError = { error ->
                if (token == searchGeneration) {
                    updateState {
                        copy(
                            isLoading = false,
                            isLoadingMore = false,
                            errorMessage = error.toUserMessage(),
                        )
                    }
                }
            },
        ) {
            if (trimmed.isNotBlank()) {
                preferencesRepository.addRecentSearch(trimmed)
            }
            var filteredItems = emptyList<PostSummary>()
            var requestedPage = 1
            var pagesRead = 0
            var currentPage = 1
            var nextAvailable = false
            while (true) {
                val page = fetchSearchPage(trimmed, selectedSlug, requestedPage)
                if (token != searchGeneration) return@launchGuarded
                pagesRead++
                currentPage = page.pagination.current ?: requestedPage
                nextAvailable = page.pagination.nextUrl != null
                val seen = filteredItems.asSequence().map { it.id }.toHashSet()
                val matches = filterResults(page.items, trimmed, selectedSlug, categoryName)
                    .filter { seen.add(it.id) }
                filteredItems = filteredItems + matches
                requestedPage = currentPage + 1
                if (!combinedFilter || filteredItems.isNotEmpty() || !nextAvailable || pagesRead >= MAX_INITIAL_COMBINED_PAGES) {
                    break
                }
            }
            if (token != searchGeneration) return@launchGuarded
            updateState {
                copy(
                    results = filteredItems,
                    currentPage = currentPage,
                    hasNextPage = nextAvailable,
                    isLoading = false,
                    isLoadingMore = false,
                    errorMessage = null,
                )
            }
        }
    }

    private fun filterResults(
        items: List<PostSummary>,
        query: String,
        slug: String?,
        categoryName: String?,
    ): List<PostSummary> {
        if (slug.isNullOrBlank() || query.isBlank()) return items
        val label = categoryName ?: slug
        return items.filter { post ->
            post.categories.any { it.equals(label, ignoreCase = true) || it.equals(slug, ignoreCase = true) }
        }
    }

    private suspend fun fetchSearchPage(query: String, slug: String?, page: Int): PostPage {
        return if (query.isNotBlank()) {
            contentRepository.searchPosts(query, page = page)
        } else {
            contentRepository.getCategoryPage(requireNotNull(slug), page = page)
        }
    }

    private fun loadNextPage() {
        val snapshot = currentState
        if (snapshot.isLoading || snapshot.isLoadingMore || !snapshot.hasNextPage) return
        val token = searchGeneration
        val trimmed = submittedQuery
        val selectedSlug = snapshot.selectedCategorySlug
        if (trimmed.isBlank() && selectedSlug.isNullOrBlank()) return
        val categoryName = selectedSlug?.let { slug ->
            currentState.categories.firstOrNull { it.slug == slug }?.name
        }

        activeSearchJob?.cancel()
        updateState { copy(isLoadingMore = true, errorMessage = null) }
        activeSearchJob = launchGuarded(
            onError = { error ->
                if (token == searchGeneration) {
                    updateState { copy(isLoadingMore = false) }
                    emitError(error)
                }
            },
        ) {
            val appended = mutableListOf<PostSummary>()
            val knownIds = snapshot.results.map { it.id }.toMutableSet()
            var pageNumber = snapshot.currentPage + 1
            var currentPage = snapshot.currentPage
            var nextAvailable = snapshot.hasNextPage
            var pagesRead = 0
            while (true) {
                val page = fetchSearchPage(trimmed, selectedSlug, pageNumber)
                if (token != searchGeneration) return@launchGuarded
                pagesRead++
                currentPage = page.pagination.current ?: pageNumber
                nextAvailable = page.pagination.nextUrl != null
                filterResults(page.items, trimmed, selectedSlug, categoryName).forEach { item ->
                    if (knownIds.add(item.id)) appended.add(item)
                }
                pageNumber = currentPage + 1
                if (appended.isNotEmpty() || !nextAvailable || pagesRead >= MAX_LOAD_MORE_PAGES) {
                    break
                }
            }
            if (token != searchGeneration) return@launchGuarded
            updateState {
                val latestIds = results.map { it.id }.toHashSet()
                val fresh = appended.filter { it.id !in latestIds }
                copy(
                    results = results + fresh,
                    currentPage = currentPage,
                    hasNextPage = nextAvailable,
                    isLoadingMore = false,
                )
            }
        }
    }
}
