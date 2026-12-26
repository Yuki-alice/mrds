package com.app.mrds.feature.search.presentation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.Category
import com.app.mrds.core.model.TopicKind
import com.app.mrds.core.ui.adaptive.rememberWindowLayout
import com.app.mrds.core.ui.component.CollectAppErrors
import com.app.mrds.core.ui.component.EmptyState
import com.app.mrds.core.ui.component.ErrorState
import com.app.mrds.core.ui.component.PostFeedItem
import com.app.mrds.core.ui.component.PostFeedItemStyle
import com.app.mrds.core.ui.component.PostListSkeleton
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons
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
    onOpenSearch: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    viewModel: TopicListViewModel = koinViewModel(parameters = { parametersOf(kind, slug) }),
    imageLoader: ArticleImageLoader = koinInject(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    CollectAppErrors(errors = viewModel.errors, snackbarHostState = snackbar)
    val windowLayout = rememberWindowLayout()
    val phone = windowLayout.isCompactWidth
    val sidePad = if (phone) 20.dp else 44.dp
    val displayTitle = state.categories.firstOrNull { it.slug == state.selectedSlug }?.name
        ?: title.ifBlank { slug }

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
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.widthIn(max = 980.dp).fillMaxWidth()) {
                    TopicTopBar(
                        phone = phone,
                        title = displayTitle,
                        onBack = onBack,
                        onOpenSearch = onOpenSearch,
                    )
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(Modifier.widthIn(max = 980.dp).fillMaxWidth().fillMaxHeight()) {
                Column(Modifier.fillMaxSize()) {
                    if (kind == TopicKind.CATEGORY && state.categories.isNotEmpty()) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = sidePad, vertical = 12.dp),
                        ) {
                            TopicCategoryChoices(
                                categories = state.categories,
                                selectedSlug = state.selectedSlug,
                                onSelect = { viewModel.onAction(TopicUiAction.SelectCategory(it)) },
                            )
                        }
                    }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        when {
                            isLoading && items.isEmpty() -> PostListSkeleton()
                            errorMessage != null && items.isEmpty() -> ErrorState(
                                message = errorMessage.orEmpty(),
                                onRetry = ::reload,
                            )
                            items.isEmpty() -> EmptyState(
                                title = "暂无内容",
                                actionLabel = "刷新",
                                onAction = ::reload,
                            )
                            else -> LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(start = sidePad, end = sidePad, bottom = 40.dp),
                            ) {
                                item(key = "topic_count", contentType = "count") {
                                    Text(
                                        text = "${items.size} 篇文章",
                                        modifier = Modifier.padding(top = 14.dp, bottom = 8.dp),
                                        color = MaterialTheme.colorScheme.primary,
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp,
                                        fontWeight = FontWeight(610),
                                    )
                                }
                                itemsIndexed(
                                    items = items,
                                    key = { _, post -> post.id },
                                    contentType = { _, _ -> "post" },
                                ) { index, post ->
                                    PostFeedItem(
                                        post = post,
                                        imageLoader = imageLoader,
                                        onClick = { onOpenPost(post.id, post.title, post.coverUrl) },
                                        style = if (phone) PostFeedItemStyle.PHONE_LIST else PostFeedItemStyle.WIDE_LIST,
                                        showDivider = index < items.lastIndex,
                                    )
                                }
                                if (hasNextPage || isLoadingMore) {
                                    item(key = "__more__", contentType = "footer") {
                                        Box(
                                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (isLoadingMore) {
                                                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                                            } else {
                                                TextButton(
                                                    onClick = {
                                                        viewModel.onAction(TopicUiAction.Next)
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
        }
    }
}

@Composable
private fun TopicTopBar(
    phone: Boolean,
    title: String,
    onBack: () -> Unit,
    onOpenSearch: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(if (phone) 66.dp else 88.dp)
            .padding(horizontal = if (phone) 20.dp else 44.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (phone) 10.dp else 14.dp),
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
            AppIcon(AppIcons.ArrowBack, contentDescription = "返回", modifier = Modifier.size(24.dp))
        }
        Text(
            text = title,
            modifier = Modifier.weight(1f, fill = false),
            fontSize = if (phone) 22.sp else 28.sp,
            lineHeight = if (phone) 28.sp else 36.sp,
            fontWeight = if (phone) FontWeight(560) else FontWeight(680),
            letterSpacing = if (phone) 0.sp else (-0.5).sp,
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (onOpenSearch != null) {
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onOpenSearch, modifier = Modifier.size(42.dp)) {
                AppIcon(AppIcons.Search, contentDescription = "搜索", modifier = Modifier.size(24.dp))
            }
        }
    }
}

@Composable
private fun TopicCategoryChoices(
    categories: List<Category>,
    selectedSlug: String?,
    onSelect: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        categories.forEach { cat ->
            val selected = cat.slug == selectedSlug
            Surface(
                onClick = { onSelect(cat.slug) },
                shape = if (selected) RoundedCornerShape(24.dp) else RoundedCornerShape(10.dp),
                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    modifier = Modifier.height(34.dp).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (selected) AppIcon(AppIcons.CheckCircle, null, Modifier.size(16.dp))
                    Text(
                        cat.name,
                        fontSize = 14.sp,
                        fontWeight = if (selected) FontWeight(600) else FontWeight(400),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
