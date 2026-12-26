package com.app.mrds.feature.feed.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.PostSummary
import com.app.mrds.core.ui.adaptive.LocalFeedNavigationOverlap
import com.app.mrds.core.ui.adaptive.LocalFeedReselections
import com.app.mrds.core.ui.component.EmptyState
import com.app.mrds.core.ui.component.ErrorState
import com.app.mrds.core.ui.component.OfflineState
import com.app.mrds.core.ui.component.PostListSkeleton
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons
import com.app.mrds.core.ui.theme.ThemeExtras
import kotlinx.coroutines.flow.collectLatest

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FeedScreen(
    state: FeedUiState,
    layout: FeedLayout,
    selectedPostId: String?,
    imageLoader: ArticleImageLoader,
    snackbarHostState: SnackbarHostState,
    onAction: (FeedUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollStates = rememberSaveableStateHolder()
    val overlap = LocalFeedNavigationOverlap.current
    val scrollBehavior = if (layout.inlineHeader) null else TopAppBarDefaults.enterAlwaysScrollBehavior()
    val hasContent = state.items.isNotEmpty()
    LaunchedEffect(scrollBehavior, state.selectedCategorySlug, hasContent) {
        scrollBehavior?.state?.heightOffset = 0f
    }
    var showAllCategoriesSheet by remember { mutableStateOf(false) }

    val selectChannel: (String?) -> Unit = { slug ->
        showAllCategoriesSheet = false
        onAction(FeedUiAction.SelectCategory(slug))
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        snackbarHost = { SnackbarHost(snackbarHostState, Modifier.padding(bottom = overlap)) },
        topBar = {
            FeedHeader(
                scrollBehavior = scrollBehavior,
                layout = layout,
                categories = state.categories,
                selectedSlug = state.selectedCategorySlug,
                cardMode = state.cardMode,
                onSearch = { onAction(FeedUiAction.ClickSearch) },
                onRefresh = { onAction(FeedUiAction.Refresh) },
                onToggleMode = { onAction(FeedUiAction.ToggleCardMode) },
                onSelect = selectChannel,
                onShowChannels = { showAllCategoriesSheet = true },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(bottom = if (hasContent) 0.dp else overlap),
        ) {
            if (state.isOffline && state.items.isNotEmpty()) {
                OfflineQuickBanner(
                    archivedCount = state.archivedCount,
                    onOpenDownloads = { onAction(FeedUiAction.OpenDownloads) },
                )
            }

            PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = { onAction(FeedUiAction.Refresh) },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                when {
                    state.isInitialLoading && state.items.isEmpty() -> {
                        PostListSkeleton(
                            itemCount = if (layout.isGrid) layout.columns * 2 else 6,
                            gridColumns = if (layout.isGrid) layout.columns else 1,
                        )
                    }
                    state.blockingErrorMessage != null && state.items.isEmpty() -> {
                        if (state.isOffline) {
                            OfflineState(
                                onRetry = { onAction(FeedUiAction.Refresh) },
                                onOpenDownloads = { onAction(FeedUiAction.OpenDownloads) },
                            )
                        } else {
                            ErrorState(
                                message = state.blockingErrorMessage,
                                onRetry = { onAction(FeedUiAction.Refresh) },
                                secondaryActionLabel = if (state.archivedCount > 0) "查看已下载" else null,
                                onSecondaryAction = if (state.archivedCount > 0) {
                                    { onAction(FeedUiAction.OpenDownloads) }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                    state.items.isEmpty() -> {
                        EmptyState(
                            title = "当前分类暂无内容",
                            subtitle = "试试下拉刷新或切换其他分类频道",
                            actionLabel = if (state.selectedCategorySlug != null) "回到全部" else "刷新",
                            onAction = {
                                if (state.selectedCategorySlug != null) {
                                    onAction(FeedUiAction.SelectCategory(null))
                                } else {
                                    onAction(FeedUiAction.Refresh)
                                }
                            },
                        )
                    }
                    else -> scrollStates.SaveableStateProvider("category:" + state.selectedCategorySlug.orEmpty()) {
                        FeedGrid(
                            scrollBehavior = scrollBehavior,
                            layout = layout,
                            selectedPostId = selectedPostId,
                            items = state.items,
                            showCategory = state.selectedCategorySlug == null && layout.hasCategorySpace,
                            imageLoader = imageLoader,
                            hasNextPage = state.hasNextPage,
                            isLoadingMore = state.isLoadingMore,
                            loadMoreErrorMessage = state.loadMoreErrorMessage,
                            readPostIds = state.readPostIds,
                            onPostClick = { onAction(FeedUiAction.OpenPost(it)) },
                            onLoadNextPage = { onAction(FeedUiAction.LoadNextPage) },
                        )
                    }
                }
            }
        }
    }

    if (showAllCategoriesSheet) {
        ChannelSheet(
            wide = !layout.isPhone,
            categories = state.categories,
            selectedSlug = state.selectedCategorySlug,
            onDismiss = { showAllCategoriesSheet = false },
            onSelect = selectChannel,
        )
    }
}

@Composable
private fun OfflineQuickBanner(
    archivedCount: Int,
    onOpenDownloads: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = ThemeExtras.semantic.warning.container,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(
                    symbol = AppIcons.WifiOff,
                    contentDescription = null,
                    tint = ThemeExtras.semantic.warning.onContainer,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = if (archivedCount > 0) "离线中 · 本地已有 $archivedCount 篇归档" else "当前处于离线状态",
                    style = MaterialTheme.typography.labelLarge,
                    color = ThemeExtras.semantic.warning.onContainer,
                )
            }
            FilledTonalButton(onClick = onOpenDownloads) {
                Text("去已下载")
            }
        }
    }
}

private data class FeedGridMetrics(
    val columns: Int,
    val horizontalPaddingDp: Int,
    val topPaddingDp: Int,
    val bottomPaddingDp: Int,
    val horizontalGapDp: Int,
    val verticalGapDp: Int,
)

private fun FeedLayout.gridMetrics(): FeedGridMetrics = when (arrangement) {
    FeedArrangement.PHONE_GRID -> FeedGridMetrics(columns, horizontalPaddingDp, 12, 26, 12, 22)
    FeedArrangement.PHONE_LIST -> FeedGridMetrics(1, horizontalPaddingDp, 0, 26, 0, 0)
    FeedArrangement.WIDE_GRID -> FeedGridMetrics(columns, horizontalPaddingDp, 20, 44, 20, 28)
    FeedArrangement.WIDE_LIST -> FeedGridMetrics(1, horizontalPaddingDp, 8, 50, 0, 0)
    FeedArrangement.SPLIT_DUO -> FeedGridMetrics(2, horizontalPaddingDp, 12, 20, 12, 22)
    FeedArrangement.SPLIT_COLUMN -> FeedGridMetrics(1, horizontalPaddingDp, 0, 24, 0, 0)
}

@Composable
private fun FeedGrid(
    scrollBehavior: TopAppBarScrollBehavior?,
    layout: FeedLayout,
    selectedPostId: String?,
    items: List<PostSummary>,
    showCategory: Boolean,
    imageLoader: ArticleImageLoader,
    hasNextPage: Boolean,
    isLoadingMore: Boolean,
    loadMoreErrorMessage: String?,
    readPostIds: Set<String>,
    onPostClick: (PostSummary) -> Unit,
    onLoadNextPage: () -> Unit,
) {
    val gridState = rememberLazyStaggeredGridState()
    val overlap = LocalFeedNavigationOverlap.current
    val shouldLoadMore by remember {
        derivedStateOf {
            val total = gridState.layoutInfo.totalItemsCount
            val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            gridState.isScrollInProgress && total > 0 && lastVisible >= total - 4
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore && hasNextPage && !isLoadingMore) {
            onLoadNextPage()
        }
    }

    val reselections = LocalFeedReselections.current
    // 分栏时再次点击首页只负责关闭详情，保留左栏的阅读位置。
    LaunchedEffect(reselections, gridState, scrollBehavior, layout.inPane) {
        if (layout.inPane) return@LaunchedEffect
        reselections.collectLatest {
            gridState.animateScrollToItem(0)
            scrollBehavior?.state?.heightOffset = 0f
        }
    }
    val metrics = layout.gridMetrics()

    // 每列独立接续下一张卡片，竖图不会让相邻列留出整行空白。
    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Fixed(metrics.columns),
        state = gridState,
        modifier = Modifier.fillMaxSize()
            .then(if (scrollBehavior != null) Modifier.nestedScroll(scrollBehavior.nestedScrollConnection) else Modifier),
        contentPadding = PaddingValues(
            start = metrics.horizontalPaddingDp.dp,
            top = metrics.topPaddingDp.dp,
            end = metrics.horizontalPaddingDp.dp,
            bottom = metrics.bottomPaddingDp.dp + overlap,
        ),
        horizontalArrangement = Arrangement.spacedBy(metrics.horizontalGapDp.dp),
        verticalItemSpacing = metrics.verticalGapDp.dp,
    ) {
        items(
            items = items,
            key = { it.id },
            contentType = { layout.arrangement },
        ) { post ->
            FeedPost(
                post = post,
                layout = layout,
                selected = post.id == selectedPostId,
                read = post.id in readPostIds,
                showCategory = showCategory,
                imageLoader = imageLoader,
                onClick = { onPostClick(post) },
                modifier = Modifier.animateItem(),
            )
        }
        if (isLoadingMore || hasNextPage || loadMoreErrorMessage != null) {
            item(
                key = "__footer__",
                contentType = "footer",
                span = StaggeredGridItemSpan.FullLine,
            ) {
                LoadMoreFooter(
                    isLoadingMore = isLoadingMore,
                    hasNextPage = hasNextPage,
                    loadMoreErrorMessage = loadMoreErrorMessage,
                    onLoadMore = onLoadNextPage,
                )
            }
        }
    }
}

@Composable
private fun LoadMoreFooter(
    isLoadingMore: Boolean,
    hasNextPage: Boolean,
    loadMoreErrorMessage: String?,
    onLoadMore: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            isLoadingMore -> CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            loadMoreErrorMessage != null -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = loadMoreErrorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
                TextButton(onClick = onLoadMore) {
                    Text("重试加载")
                }
            }
            hasNextPage -> TextButton(onClick = onLoadMore) {
                Text("加载更多")
            }
        }
    }
}
