package com.app.mrds.feature.feed.presentation

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.mvi.CollectEffect
import com.app.mrds.core.ui.adaptive.WindowLayout
import com.app.mrds.core.ui.component.CollectAppErrors
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

@Composable
internal fun FeedRoute(
    windowLayout: WindowLayout,
    hasSideDetailOpen: Boolean,
    selectedPostId: String?,
    onNavigateToSearch: () -> Unit,
    onNavigateToDetail: (postId: String, title: String, coverUrl: String?) -> Unit,
    onNavigateToDownloads: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: FeedViewModel = koinViewModel(),
    imageLoader: ArticleImageLoader = koinInject(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val feedLayout = remember(windowLayout, state.cardMode, hasSideDetailOpen) {
        windowLayout.toFeedLayout(state.cardMode, hasSideDetailOpen)
    }

    CollectAppErrors(
        errors = viewModel.errors,
        snackbarHostState = snackbarHostState,
        onRetry = { viewModel.onAction(FeedUiAction.Refresh) },
    )

    CollectEffect(viewModel.effect) { effect ->
        when (effect) {
            FeedUiEffect.NavigateToSearch -> onNavigateToSearch()
            is FeedUiEffect.NavigateToDetail -> onNavigateToDetail(
                effect.postId,
                effect.title,
                effect.coverUrl,
            )
            FeedUiEffect.NavigateToDownloads -> onNavigateToDownloads()
        }
    }

    FeedScreen(
        state = state,
        selectedPostId = selectedPostId,
        layout = feedLayout,
        imageLoader = imageLoader,
        snackbarHostState = snackbarHostState,
        onAction = viewModel::onAction,
        modifier = modifier,
    )
}
