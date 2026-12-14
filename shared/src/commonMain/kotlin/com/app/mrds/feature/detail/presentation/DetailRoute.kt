package com.app.mrds.feature.detail.presentation

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.TopicKind
import com.app.mrds.core.mvi.CollectEffect
import com.app.mrds.core.ui.adaptive.MrdsWindowLayout
import com.app.mrds.core.ui.component.CollectAppErrors
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
internal fun DetailRoute(
    postId: String,
    initialTitle: String,
    initialCoverUrl: String?,
    openCommentsInitially: Boolean,
    windowLayout: MrdsWindowLayout,
    onBack: () -> Unit,
    onFullscreenChanged: (Boolean) -> Unit,
    onOpenTopic: (TopicKind, slug: String, title: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DetailViewModel = koinViewModel(
        key = "detail-$postId",
        parameters = { parametersOf(postId, initialTitle, initialCoverUrl, openCommentsInitially) },
    ),
    imageLoader: ArticleImageLoader = koinInject(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    CollectAppErrors(errors = viewModel.errors, snackbarHostState = snackbarHostState)

    val listState = rememberLazyListState()
    CollectEffect(viewModel.effect) { effect ->
        when (effect) {
            DetailUiEffect.Back -> {
                onFullscreenChanged(false)
                onBack()
            }
            is DetailUiEffect.OpenTagList -> onOpenTopic(TopicKind.TAG, effect.slug, effect.label)
            is DetailUiEffect.OpenCategoryList -> onOpenTopic(TopicKind.CATEGORY, effect.slug, effect.name)
            is DetailUiEffect.OpenAuthorList -> onOpenTopic(TopicKind.AUTHOR, effect.authorId, effect.name)
            is DetailUiEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
            is DetailUiEffect.ScrollToBlock -> {
                val index = viewModel.state.value.detail?.blocks?.indexOfFirst { it.blockId == effect.blockId } ?: -1
                if (index >= 0 && listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0) {
                    listState.scrollToItem(index + 1)
                }
            }
        }
    }

    DetailScreen(
        listState = listState,
        state = state,
        windowLayout = windowLayout,
        imageLoader = imageLoader,
        snackbarHostState = snackbarHostState,
        selectVideoUrl = viewModel::selectVideoSourceUrl,
        onAction = { action ->
            if (action == DetailUiAction.ToggleFullscreen) {
                onFullscreenChanged(!state.isImmersiveFullscreen)
            }
            viewModel.onAction(action)
        },
        modifier = modifier,
    )
}
