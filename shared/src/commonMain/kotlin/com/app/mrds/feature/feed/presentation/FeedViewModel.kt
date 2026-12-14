package com.app.mrds.feature.feed.presentation

import androidx.lifecycle.viewModelScope
import com.app.mrds.core.domain.ContentRepository
import com.app.mrds.core.domain.DownloadRepository
import com.app.mrds.core.domain.NetworkDiagnosticsRepository
import com.app.mrds.core.domain.PreferencesRepository
import com.app.mrds.core.model.FeedCardMode
import com.app.mrds.core.model.PostPage
import com.app.mrds.core.mvi.BaseViewModel
import com.app.mrds.core.ui.component.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

internal class FeedViewModel(
    private val contentRepository: ContentRepository,
    private val preferencesRepository: PreferencesRepository,
    private val networkDiagnosticsRepository: NetworkDiagnosticsRepository,
    private val downloadRepository: DownloadRepository,
) : BaseViewModel<FeedUiAction, FeedUiState, FeedUiEffect>(FeedUiState()) {

    private var offlineFlag = false

    init {
        viewModelScope.launch {
            preferencesRepository.getPreferencesStream().collect { prefs ->
                updateState { copy(cardMode = prefs.feedCardMode) }
            }
        }
        viewModelScope.launch {
            networkDiagnosticsRepository.getNetworkStatusStream().collect { status ->
                offlineFlag = !status.connected
                updateState { copy(isOffline = offlineFlag) }
            }
        }
        viewModelScope.launch {
            downloadRepository.getArchivesStream().collect { archives ->
                updateState { copy(archivedCount = archives.size) }
            }
        }
        loadInitial()
    }

    override fun isOfflineForErrors(): Boolean = offlineFlag

    override fun onAction(action: FeedUiAction) {
        when (action) {
            FeedUiAction.Refresh -> refresh()
            FeedUiAction.LoadNextPage -> loadNextPage()
            is FeedUiAction.SelectCategory -> selectCategory(action.slug)
            FeedUiAction.ToggleCardMode -> toggleCardMode()
            FeedUiAction.ClickSearch -> sendEffect(FeedUiEffect.NavigateToSearch)
            is FeedUiAction.OpenPost -> sendEffect(
                FeedUiEffect.NavigateToDetail(
                    postId = action.post.id,
                    title = action.post.title,
                    coverUrl = action.post.coverUrl,
                ),
            )
            FeedUiAction.OpenDownloads -> sendEffect(FeedUiEffect.NavigateToDownloads)
        }
    }

    private fun loadInitial() {
        launchGuarded(
            onStart = {
                updateState {
                    copy(isInitialLoading = items.isEmpty(), blockingErrorMessage = null)
                }
            },
            onError = { error ->
                if (currentState.items.isEmpty()) {
                    updateState {
                        copy(
                            isInitialLoading = false,
                            blockingErrorMessage = error.toUserMessage(),
                        )
                    }
                } else {
                    updateState { copy(isInitialLoading = false) }
                    emitError(error)
                }
            },
        ) {
            val slug = currentState.selectedCategorySlug
            val (categories, page) = coroutineScope {
                val catsDeferred = async {
                    try {
                        contentRepository.getCategories()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        currentState.categories
                    }
                }
                val pageDeferred = async { fetchPage(slug, page = 1) }
                catsDeferred.await() to pageDeferred.await()
            }
            updateState {
                copy(
                    categories = categories.ifEmpty { this.categories },
                    items = page.items,
                    currentPage = page.pagination.current ?: 1,
                    hasNextPage = page.pagination.nextUrl != null,
                    isInitialLoading = false,
                    blockingErrorMessage = null,
                )
            }
        }
    }

    private fun refresh() {
        if (currentState.isRefreshing) return
        val slug = currentState.selectedCategorySlug
        launchGuarded(
            onStart = {
                updateState {
                    copy(isRefreshing = true, blockingErrorMessage = null)
                }
            },
            onError = { error ->
                updateState {
                    copy(
                        isRefreshing = false,
                        isInitialLoading = false,
                        blockingErrorMessage = if (items.isEmpty()) error.toUserMessage() else null,
                    )
                }
                if (currentState.items.isNotEmpty()) emitError(error)
            },
        ) {
            val page = fetchPage(slug, page = 1)
            val cats = if (currentState.categories.isEmpty()) {
                runCatching { contentRepository.getCategories() }.getOrElse { emptyList() }
            } else {
                currentState.categories
            }
            updateState {
                copy(
                    categories = cats.ifEmpty { this.categories },
                    items = page.items,
                    currentPage = page.pagination.current ?: 1,
                    hasNextPage = page.pagination.nextUrl != null,
                    isRefreshing = false,
                    isInitialLoading = false,
                    blockingErrorMessage = null,
                )
            }
        }
    }

    private fun selectCategory(slug: String?) {
        if (slug == currentState.selectedCategorySlug && currentState.items.isNotEmpty()) return
        updateState {
            copy(
                selectedCategorySlug = slug,
                items = emptyList(),
                currentPage = 1,
                hasNextPage = false,
                isInitialLoading = true,
                blockingErrorMessage = null,
            )
        }
        launchGuarded(
            onError = { error ->
                updateState {
                    copy(
                        isInitialLoading = false,
                        blockingErrorMessage = error.toUserMessage(),
                    )
                }
            },
        ) {
            val page = fetchPage(slug, page = 1)
            if (currentState.selectedCategorySlug == slug) {
                updateState {
                    copy(
                        items = page.items,
                        currentPage = page.pagination.current ?: 1,
                        hasNextPage = page.pagination.nextUrl != null,
                        isInitialLoading = false,
                        blockingErrorMessage = null,
                    )
                }
            }
        }
    }

    private fun loadNextPage() {
        val snapshot = currentState
        if (snapshot.isInitialLoading || snapshot.isRefreshing || snapshot.isLoadingMore || !snapshot.hasNextPage) {
            return
        }
        val nextPage = snapshot.currentPage + 1
        val slug = snapshot.selectedCategorySlug
        launchGuarded(
            onStart = { updateState { copy(isLoadingMore = true) } },
            onError = { error ->
                updateState { copy(isLoadingMore = false) }
                emitError(error)
            },
        ) {
            val page = fetchPage(slug, page = nextPage)
            if (currentState.selectedCategorySlug == slug) {
                updateState {
                    val existingIds = items.asSequence().map { it.id }.toHashSet()
                    val merged = items + page.items.filter { it.id !in existingIds }
                    copy(
                        items = merged,
                        currentPage = page.pagination.current ?: nextPage,
                        hasNextPage = page.pagination.nextUrl != null,
                        isLoadingMore = false,
                    )
                }
            } else {
                updateState { copy(isLoadingMore = false) }
            }
        }
    }

    private fun toggleCardMode() {
        val next = when (currentState.cardMode) {
            FeedCardMode.COMPACT -> FeedCardMode.LARGE
            FeedCardMode.LARGE -> FeedCardMode.COMPACT
        }
        updateState { copy(cardMode = next) }
        viewModelScope.launch {
            preferencesRepository.updatePreferences { it.copy(feedCardMode = next) }
        }
    }

    private suspend fun fetchPage(slug: String?, page: Int): PostPage {
        return if (slug.isNullOrBlank()) {
            contentRepository.getHomePage(page)
        } else {
            contentRepository.getCategoryPage(slug, page)
        }
    }
}
