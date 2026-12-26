package com.app.mrds.feature.detail.presentation

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.TopicKind
import com.app.mrds.core.mvi.CollectEffect
import com.app.mrds.core.ui.adaptive.WindowLayout
import com.app.mrds.core.ui.component.CollectAppErrors
import com.app.mrds.navigation.DetailCommentsBackCallbacks
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
internal fun DetailRoute(
    postId: String,
    initialTitle: String,
    initialCoverUrl: String?,
    openCommentsInitially: Boolean,
    windowLayout: WindowLayout,
    onBack: () -> Unit,
    onFullscreenChanged: (Boolean) -> Unit,
    onOpenTopic: (TopicKind, slug: String, title: String) -> Unit,
    onCommentsOpenChanged: (Boolean) -> Unit = {},
    onOpenPost: ((postId: String) -> Unit)? = null,
    modifier: Modifier = Modifier,
    onRegisterCommentsBackHandler: (DetailCommentsBackCallbacks?) -> Unit = {},
    viewModel: DetailViewModel = koinViewModel(
        key = "detail-$postId",
        parameters = { parametersOf(postId, initialTitle, initialCoverUrl, openCommentsInitially) },
    ),
    imageLoader: ArticleImageLoader = koinInject(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    // 宽屏分栏下打开评论时通知外层收起左侧列表（保持导航轨），关闭时恢复分栏。
    LaunchedEffect(state.commentsOpen) { onCommentsOpenChanged(state.commentsOpen) }

    CollectAppErrors(errors = viewModel.errors, snackbarHostState = snackbarHostState)

    val listState = rememberLazyListState()
    // 在事件发生时同步读 ViewModel 权威状态，不维护跨层状态镜像，也不靠 LaunchedEffect 回写。
    DisposableEffect(viewModel, onRegisterCommentsBackHandler) {
        onRegisterCommentsBackHandler(
            DetailCommentsBackCallbacks(
                closeComments = { viewModel.onAction(DetailUiAction.CloseComments) },
                isCommentsOpen = { viewModel.state.value.commentsOpen },
            ),
        )
        onDispose { onRegisterCommentsBackHandler(null) }
    }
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
                    if (effect.offsetFraction > 0f) {
                        val blockSize = listState.layoutInfo.visibleItemsInfo
                            .firstOrNull { it.index == index + 1 }?.size ?: 0
                        if (blockSize > 0) {
                            listState.scrollToItem(index + 1, (blockSize * effect.offsetFraction).toInt())
                        }
                    }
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
        onOpenPost = onOpenPost,
    )
}
