package com.app.mrds.feature.search.presentation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.TopicKind
import com.app.mrds.core.ui.component.CollectAppErrors
import com.app.mrds.core.ui.component.CompactPostRow
import com.app.mrds.core.ui.component.MrdsEmptyState
import com.app.mrds.core.ui.component.MrdsErrorState
import com.app.mrds.core.ui.component.PostListSkeleton
import com.app.mrds.core.ui.icon.MrdsIcons
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TopicListRoute(
    kind: TopicKind,
    slug: String,
    title: String,
    onBack: () -> Unit,
    onOpenPost: (postId: String, title: String, coverUrl: String?) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TopicListViewModel = koinViewModel(parameters = { parametersOf(kind, slug) }),
    imageLoader: ArticleImageLoader = koinInject(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    CollectAppErrors(errors = viewModel.errors, snackbarHostState = snackbar)
    val items = state.items
    val isLoading = state.isLoading
    val isLoadingMore = state.isLoadingMore
    val errorMessage = state.errorMessage
    val hasNextPage = state.hasNextPage
    fun reload() = viewModel.onAction(TopicUiAction.Refresh)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(MrdsIcons.ArrowBack, contentDescription = "返回")
                    }
                },
                title = { Text(title.ifBlank { slug }) },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when {
                isLoading && items.isEmpty() -> PostListSkeleton()
                errorMessage != null && items.isEmpty() -> MrdsErrorState(
                    message = errorMessage.orEmpty(),
                    onRetry = ::reload,
                )
                items.isEmpty() -> MrdsEmptyState(
                    title = "暂无内容",
                    actionLabel = "刷新",
                    onAction = ::reload,
                )
                else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                    itemsIndexed(items, key = { _, post -> post.id }) { index, post ->
                        CompactPostRow(
                            post = post,
                            imageLoader = imageLoader,
                            onClick = { onOpenPost(post.id, post.title, post.coverUrl) },
                            showDivider = index < items.lastIndex,
                        )
                    }
                    if (hasNextPage || isLoadingMore) {
                        item(key = "__more__") {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isLoadingMore) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                                } else {
                                    TextButton(
                                        onClick = { viewModel.onAction(TopicUiAction.Next) },
                                    ) {
                                        Text("加载更多")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
