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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.app.mrds.core.domain.ContentRepository
import com.app.mrds.core.error.toAppError
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.PostPage
import com.app.mrds.core.model.PostSummary
import com.app.mrds.core.ui.component.CompactPostRow
import com.app.mrds.core.ui.component.MrdsEmptyState
import com.app.mrds.core.ui.component.MrdsErrorState
import com.app.mrds.core.ui.component.PostListSkeleton
import com.app.mrds.core.ui.component.toUserMessage
import com.app.mrds.core.ui.icon.MrdsIcons
import com.app.mrds.feature.feed.navigation.TopicKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TopicListRoute(
    kind: TopicKind,
    slug: String,
    title: String,
    onBack: () -> Unit,
    onOpenPost: (postId: String, title: String, coverUrl: String?) -> Unit,
    modifier: Modifier = Modifier,
    contentRepository: ContentRepository = koinInject(),
    imageLoader: ArticleImageLoader = koinInject(),
) {
    var items by remember { mutableStateOf<List<PostSummary>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var currentPage by remember { mutableStateOf(1) }
    var hasNextPage by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    suspend fun load(page: Int): PostPage = when (kind) {
        TopicKind.CATEGORY -> contentRepository.getCategoryPage(slug, page)
        TopicKind.TAG -> contentRepository.getTagPage(slug, page)
        TopicKind.AUTHOR -> contentRepository.getAuthorPage(slug, page)
        TopicKind.ARCHIVE -> {
            val archivePage = contentRepository.getArchiveIndexPage(page)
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

    fun reload() {
        scope.launch {
            isLoading = true
            errorMessage = null
            try {
                val page = load(1)
                items = page.items
                currentPage = page.pagination.current ?: 1
                hasNextPage = page.pagination.nextUrl != null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMessage = e.toAppError().toUserMessage()
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(kind, slug) {
        reload()
    }

    Scaffold(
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
                                        onClick = {
                                            if (isLoadingMore) return@TextButton
                                            scope.launch {
                                                isLoadingMore = true
                                                try {
                                                    val next = load(currentPage + 1)
                                                    val seen = items.asSequence().map { it.id }.toHashSet()
                                                    items = items + next.items.filter { it.id !in seen }
                                                    currentPage = next.pagination.current ?: (currentPage + 1)
                                                    hasNextPage = next.pagination.nextUrl != null
                                                } catch (e: CancellationException) {
                                                    throw e
                                                } catch (_: Exception) {
                                                } finally {
                                                    isLoadingMore = false
                                                }
                                            }
                                        },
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
