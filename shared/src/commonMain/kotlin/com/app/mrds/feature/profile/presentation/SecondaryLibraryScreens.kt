package com.app.mrds.feature.profile.presentation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.mrds.core.domain.LibraryRepository
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.LibraryPost
import com.app.mrds.core.model.PostSummary
import com.app.mrds.core.ui.component.CompactPostRow
import com.app.mrds.core.ui.component.MrdsEmptyState
import com.app.mrds.core.ui.icon.MrdsIcons
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
internal fun FavoritesRoute(
    onBack: () -> Unit,
    onOpenPost: (postId: String, title: String, coverUrl: String?) -> Unit,
    libraryRepository: LibraryRepository = koinInject(),
    imageLoader: ArticleImageLoader = koinInject(),
) {
    SecondaryLibraryHost(
        title = "我的收藏",
        emptyTitle = "还没有收藏的帖子",
        emptySubtitle = "阅读帖子时点击底部或右侧「收藏」按钮即可加入这里",
        itemsFlow = libraryRepository.getFavoritesStream(),
        imageLoader = imageLoader,
        onBack = onBack,
        onOpenPost = onOpenPost,
    )
}

@Composable
internal fun WatchLaterRoute(
    onBack: () -> Unit,
    onOpenPost: (postId: String, title: String, coverUrl: String?) -> Unit,
    libraryRepository: LibraryRepository = koinInject(),
    imageLoader: ArticleImageLoader = koinInject(),
) {
    SecondaryLibraryHost(
        title = "稍后看",
        emptyTitle = "稍后看列表为空",
        emptySubtitle = "想待会再细读的帖子可以先加入「稍后看」",
        itemsFlow = libraryRepository.getWatchLaterStream(),
        imageLoader = imageLoader,
        onBack = onBack,
        onOpenPost = onOpenPost,
    )
}

@Composable
internal fun HistoryRoute(
    onBack: () -> Unit,
    onOpenPost: (postId: String, title: String, coverUrl: String?) -> Unit,
    libraryRepository: LibraryRepository = koinInject(),
    imageLoader: ArticleImageLoader = koinInject(),
) {
    val scope = rememberCoroutineScope()
    SecondaryLibraryHost(
        title = "浏览历史",
        emptyTitle = "暂无浏览记录",
        emptySubtitle = "阅读过的帖子会保存在本地历史中，方便随时回顾",
        itemsFlow = libraryRepository.getHistoryStream(),
        imageLoader = imageLoader,
        onBack = onBack,
        onOpenPost = onOpenPost,
        clearActionLabel = "清空",
        onClearAll = { scope.launch { libraryRepository.clearHistory() } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SecondaryLibraryHost(
    title: String,
    emptyTitle: String,
    emptySubtitle: String,
    itemsFlow: Flow<List<LibraryPost>>,
    imageLoader: ArticleImageLoader,
    onBack: () -> Unit,
    onOpenPost: (postId: String, title: String, coverUrl: String?) -> Unit,
    clearActionLabel: String? = null,
    onClearAll: (() -> Unit)? = null,
) {
    val listState = rememberLazyListState()
    val items by itemsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(MrdsIcons.ArrowBack, contentDescription = "返回")
                    }
                },
                title = { Text(title) },
                actions = {
                    if (clearActionLabel != null && onClearAll != null && items.isNotEmpty()) {
                        TextButton(onClick = onClearAll) {
                            Text(clearActionLabel)
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        if (items.isEmpty()) {
            MrdsEmptyState(
                title = emptyTitle,
                subtitle = emptySubtitle,
                modifier = Modifier.padding(innerPadding),
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                itemsIndexed(items, key = { _, item -> item.postId }) { index, item ->
                    CompactPostRow(
                        post = item.toPostSummary(),
                        imageLoader = imageLoader,
                        onClick = { onOpenPost(item.postId, item.title, item.coverUrl) },
                        showDivider = index < items.lastIndex,
                    )
                }
            }
        }
    }
}

private fun LibraryPost.toPostSummary(): PostSummary = PostSummary(
    id = postId,
    url = "",
    title = title,
    author = author,
    publishedAt = lastOpenedAt ?: updatedAt,
    publishedLabel = null,
    categories = categories,
    coverUrl = coverUrl,
    hot = false,
)
