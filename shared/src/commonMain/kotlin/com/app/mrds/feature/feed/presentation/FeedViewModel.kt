package com.app.mrds.feature.feed.presentation

import androidx.lifecycle.viewModelScope
import com.app.mrds.core.domain.ContentRepository
import com.app.mrds.core.domain.DownloadRepository
import com.app.mrds.core.domain.LibraryRepository
import com.app.mrds.core.domain.NetworkDiagnosticsRepository
import com.app.mrds.core.domain.PreferencesRepository
import com.app.mrds.core.model.FeedCardMode
import com.app.mrds.core.model.PostPage
import com.app.mrds.core.mvi.BaseViewModel
import com.app.mrds.core.ui.component.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.time.TimeSource

internal class FeedViewModel(
    private val contentRepository: ContentRepository,
    private val preferencesRepository: PreferencesRepository,
    private val networkDiagnosticsRepository: NetworkDiagnosticsRepository,
    private val downloadRepository: DownloadRepository,
    private val libraryRepository: LibraryRepository? = null,
) : BaseViewModel<FeedUiAction, FeedUiState, FeedUiEffect>(FeedUiState()) {

    private var loadJob: Job? = null
    private val clock = TimeSource.Monotonic.markNow()
    private var loadedAt = 0L
    private class SavedFeed(val state: FeedUiState, val loadedAt: Long)
    private val recentFeeds = linkedMapOf<String?, SavedFeed>()
    private var offlineFlag = false

    init {
        viewModelScope.launch {
            preferencesRepository.getPreferencesStream().collect { prefs ->
                updateState { copy(cardMode = prefs.feedCardMode) }
            }
        }
        viewModelScope.launch {
            networkDiagnosticsRepository.getNetworkStatusStream().collect { status ->
                val recovered = offlineFlag && status.connected
                offlineFlag = !status.connected
                updateState { copy(isOffline = offlineFlag) }
                if (recovered && currentState.items.isEmpty() && currentState.blockingErrorMessage != null) {
                    loadFirst(currentState.selectedCategorySlug, force = false)
                }
            }
        }
        viewModelScope.launch {
            downloadRepository.getArchivesStream().collect { archives ->
                updateState { copy(archivedCount = archives.size) }
            }
        }
        val library = libraryRepository
        if (library != null) {
            viewModelScope.launch {
                library.getHistoryStream().collect { history ->
                    val ids = history.mapTo(HashSet()) { it.postId }
                    if (currentState.readPostIds != ids) {
                        updateState { copy(readPostIds = ids) }
                    }
                }
            }
        }
        loadFirst(null, force = false)
    }

    override fun isOfflineForErrors(): Boolean = offlineFlag

    override fun onAction(action: FeedUiAction) {
        when (action) {
            FeedUiAction.Refresh -> loadFirst(currentState.selectedCategorySlug, force = true)
            FeedUiAction.LoadNextPage -> loadNextPage()
            is FeedUiAction.SelectCategory -> if (action.slug != currentState.selectedCategorySlug) {
                loadFirst(action.slug, force = false)
            }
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

    private fun loadFirst(slug: String?, force: Boolean) {
        if (force && currentState.isRefreshing) return
        loadJob?.cancel()
        val previous = currentState
        if (previous.selectedCategorySlug != slug && previous.items.size in 1..200) {
            recentFeeds[previous.selectedCategorySlug] = SavedFeed(previous, loadedAt)
            if (recentFeeds.size > 6) recentFeeds.remove(recentFeeds.keys.first())
        }
        val saved = recentFeeds.remove(slug)
        if (!force && saved != null && clock.elapsedNow().inWholeMilliseconds - saved.loadedAt < 60_000L) {
            loadedAt = saved.loadedAt
            updateState {
                copy(
                    selectedCategorySlug = slug,
                    items = saved.state.items,
                    currentPage = saved.state.currentPage,
                    hasNextPage = saved.state.hasNextPage,
                    isInitialLoading = false,
                    isRefreshing = false,
                    isLoadingMore = false,
                    blockingErrorMessage = null,
                    loadMoreErrorMessage = null,
                )
            }
            return
        }
        updateState {
            val switching = selectedCategorySlug != slug
            copy(
                selectedCategorySlug = slug,
                items = if (switching) emptyList() else items,
                currentPage = if (switching) 1 else currentPage,
                hasNextPage = !switching && hasNextPage,
                isInitialLoading = switching || items.isEmpty(),
                isRefreshing = force,
                isLoadingMore = false,
                blockingErrorMessage = null,
                loadMoreErrorMessage = null,
            )
        }
        loadJob = launchGuarded(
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
            val page = fetchPage(slug, page = 1, force = force)
            val categories = if (slug == null || currentState.categories.isEmpty()) {
                try {
                    contentRepository.getCategories()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    currentState.categories
                }
            } else currentState.categories
            loadedAt = clock.elapsedNow().inWholeMilliseconds
            updateState {
                copy(
                    categories = categories.ifEmpty { this.categories },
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

    private fun loadNextPage() {
        val snapshot = currentState
        if (snapshot.isInitialLoading || snapshot.isRefreshing || snapshot.isLoadingMore || !snapshot.hasNextPage) {
            return
        }
        val nextPage = snapshot.currentPage + 1
        val slug = snapshot.selectedCategorySlug
        updateState { copy(isLoadingMore = true, loadMoreErrorMessage = null) }
        loadJob = launchGuarded(
            onError = { error ->
                if (currentState.selectedCategorySlug == slug) {
                    updateState {
                        copy(
                            isLoadingMore = false,
                            loadMoreErrorMessage = error.toUserMessage(),
                        )
                    }
                }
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
                        loadMoreErrorMessage = null,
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

    private suspend fun fetchPage(slug: String?, page: Int, force: Boolean = false): PostPage {
        return if (slug.isNullOrBlank()) {
            contentRepository.getHomePage(page, force)
        } else {
            contentRepository.getCategoryPage(slug, page, force)
        }
    }
}
