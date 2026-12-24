package com.app.mrds.feature.search.presentation

import androidx.lifecycle.viewModelScope
import com.app.mrds.core.domain.ContentRepository
import com.app.mrds.core.model.PostPage
import com.app.mrds.core.model.PostSummary
import com.app.mrds.core.model.TopicKind
import com.app.mrds.core.mvi.BaseViewModel
import com.app.mrds.core.ui.component.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal class TopicListViewModel(
    private val contentRepository: ContentRepository,
    private val kind: TopicKind,
    private val slug: String,
) : BaseViewModel<TopicUiAction, TopicUiState, TopicUiEffect>(TopicUiState(selectedSlug = slug)) {
    private var fetchJob: Job? = null
    private var fetchGeneration = 0L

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
        fetch(1, targetSlug = slug, force = false)
    }

    override fun onAction(action: TopicUiAction) {
        when (action) {
            TopicUiAction.Refresh -> if (!currentState.isLoading) {
                fetch(1, targetSlug = currentState.selectedSlug ?: slug, force = true)
            }
            TopicUiAction.Next -> if (!currentState.isLoading && !currentState.isLoadingMore && currentState.hasNextPage) {
                fetch(currentState.currentPage + 1, targetSlug = currentState.selectedSlug ?: slug, force = false)
            }
            is TopicUiAction.SelectCategory -> if (action.slug != currentState.selectedSlug) {
                fetch(1, targetSlug = action.slug, force = false, selectSlug = action.slug)
            }
        }
    }

    private fun fetch(
        page: Int,
        targetSlug: String?,
        force: Boolean,
        selectSlug: String? = null,
    ) {
        fetchJob?.cancel()
        val generation = ++fetchGeneration
        updateState {
            copy(
                selectedSlug = selectSlug ?: selectedSlug,
                items = if (selectSlug != null) emptyList() else items,
                currentPage = if (selectSlug != null) 1 else currentPage,
                hasNextPage = if (selectSlug != null) false else hasNextPage,
                isLoading = page == 1,
                isLoadingMore = page > 1,
                errorMessage = null,
            )
        }
        fetchJob = launchGuarded(
            onError = { error ->
                if (generation == fetchGeneration) {
                    val hasItems = currentState.items.isNotEmpty()
                    updateState {
                        copy(
                            isLoading = false,
                            isLoadingMore = false,
                            errorMessage = if (hasItems) null else error.toUserMessage(),
                        )
                    }
                    if (page > 1 || hasItems) emitError(error)
                }
            },
        ) {
            val result = load(page, force, targetSlug)
            if (generation != fetchGeneration) return@launchGuarded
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

    private suspend fun load(page: Int, force: Boolean, targetSlug: String?): PostPage = when (kind) {
        TopicKind.CATEGORY -> contentRepository.getCategoryPage(targetSlug ?: slug, page, force)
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
