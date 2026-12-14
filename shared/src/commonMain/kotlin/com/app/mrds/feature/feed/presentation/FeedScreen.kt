package com.app.mrds.feature.feed.presentation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.Category
import com.app.mrds.core.model.FeedCardMode
import com.app.mrds.core.model.PostSummary
import com.app.mrds.core.ui.component.CompactPostRow
import com.app.mrds.core.ui.component.LargePostCard
import com.app.mrds.core.ui.component.MrdsEmptyState
import com.app.mrds.core.ui.component.MrdsErrorState
import com.app.mrds.core.ui.component.MrdsOfflineState
import com.app.mrds.core.ui.component.PostListSkeleton
import com.app.mrds.core.ui.icon.MrdsIcons
import com.app.mrds.core.ui.theme.MrdsThemeExtras

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun FeedScreen(
    state: FeedUiState,
    layout: FeedLayout,
    imageLoader: ArticleImageLoader,
    snackbarHostState: SnackbarHostState,
    onAction: (FeedUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    var searchRowExpanded by rememberSaveable { mutableStateOf(true) }
    var showAllCategoriesSheet by remember { mutableStateOf(false) }

    // Scroll collapses ONLY the search row while keeping the sticky category bar visible.
    val scrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -14f) {
                    searchRowExpanded = false
                } else if (available.y > 14f) {
                    searchRowExpanded = true
                }
                return Offset.Zero
            }
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            FeedStickyHeader(
                searchRowExpanded = searchRowExpanded,
                cardMode = state.cardMode,
                categories = state.categories,
                selectedCategorySlug = state.selectedCategorySlug,
                onClickSearch = { onAction(FeedUiAction.ClickSearch) },
                onToggleCardMode = { onAction(FeedUiAction.ToggleCardMode) },
                onSelectCategory = { onAction(FeedUiAction.SelectCategory(it)) },
                onShowAllCategories = { showAllCategoriesSheet = true },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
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
                        PostListSkeleton()
                    }
                    state.blockingErrorMessage != null && state.items.isEmpty() -> {
                        if (state.isOffline) {
                            MrdsOfflineState(
                                onRetry = { onAction(FeedUiAction.Refresh) },
                                onOpenDownloads = { onAction(FeedUiAction.OpenDownloads) },
                            )
                        } else {
                            MrdsErrorState(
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
                        MrdsEmptyState(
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
                    layout.columns <= 1 -> {
                        SingleColumnFeedList(
                            items = state.items,
                            cardMode = state.cardMode,
                            horizontalPaddingDp = layout.horizontalPaddingDp,
                            hasNextPage = state.hasNextPage,
                            isLoadingMore = state.isLoadingMore,
                            imageLoader = imageLoader,
                            onPostClick = { onAction(FeedUiAction.OpenPost(it)) },
                            onLoadNextPage = { onAction(FeedUiAction.LoadNextPage) },
                            onReachTop = { searchRowExpanded = true },
                        )
                    }
                    else -> {
                        MultiColumnFeedGrid(
                            columns = layout.columns,
                            items = state.items,
                            cardMode = state.cardMode,
                            horizontalPaddingDp = layout.horizontalPaddingDp,
                            hasNextPage = state.hasNextPage,
                            isLoadingMore = state.isLoadingMore,
                            imageLoader = imageLoader,
                            onPostClick = { onAction(FeedUiAction.OpenPost(it)) },
                            onLoadNextPage = { onAction(FeedUiAction.LoadNextPage) },
                            onReachTop = { searchRowExpanded = true },
                        )
                    }
                }
            }
        }
    }

    if (showAllCategoriesSheet) {
        ModalBottomSheet(onDismissRequest = { showAllCategoriesSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "全部频道",
                    style = MaterialTheme.typography.titleMedium,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = state.selectedCategorySlug == null,
                        onClick = {
                            showAllCategoriesSheet = false
                            onAction(FeedUiAction.SelectCategory(null))
                        },
                        label = { Text("全部") },
                    )
                    state.categories.forEach { category ->
                        FilterChip(
                            selected = state.selectedCategorySlug == category.slug,
                            onClick = {
                                showAllCategoriesSheet = false
                                onAction(FeedUiAction.SelectCategory(category.slug))
                            },
                            label = { Text(category.name) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FeedStickyHeader(
    searchRowExpanded: Boolean,
    cardMode: FeedCardMode,
    categories: List<Category>,
    selectedCategorySlug: String?,
    onClickSearch: () -> Unit,
    onToggleCardMode: () -> Unit,
    onSelectCategory: (String?) -> Unit,
    onShowAllCategories: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding(),
        ) {
            AnimatedVisibility(
                visible = searchRowExpanded,
                enter = expandVertically(),
                exit = shrinkVertically(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        onClick = onClickSearch,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = MrdsIcons.Search,
                                contentDescription = "搜索",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "搜索标题、标签或作者",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    IconButton(onClick = onToggleCardMode) {
                        Icon(
                            imageVector = if (cardMode == FeedCardMode.COMPACT) {
                                MrdsIcons.ViewAgenda
                            } else {
                                MrdsIcons.ViewList
                            },
                            contentDescription = if (cardMode == FeedCardMode.COMPACT) "切换大图卡片" else "切换紧凑列表",
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LazyRow(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(start = 16.dp, end = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "__all__") {
                        FilterChip(
                            selected = selectedCategorySlug == null,
                            onClick = { onSelectCategory(null) },
                            label = { Text("全部") },
                        )
                    }
                    items(
                        items = categories,
                        key = { it.slug },
                    ) { category ->
                        FilterChip(
                            selected = selectedCategorySlug == category.slug,
                            onClick = { onSelectCategory(category.slug) },
                            label = { Text(category.name) },
                        )
                    }
                }
                if (categories.isNotEmpty()) {
                    TextButton(
                        onClick = onShowAllCategories,
                        modifier = Modifier.padding(end = 8.dp),
                    ) {
                        Text("展开")
                    }
                }
            }
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MrdsThemeExtras.semantic.hairlineDivider,
            )
        }
    }
}

@Composable
private fun OfflineQuickBanner(
    archivedCount: Int,
    onOpenDownloads: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MrdsThemeExtras.semantic.warningContainer,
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
                Icon(
                    imageVector = MrdsIcons.WifiOff,
                    contentDescription = null,
                    tint = MrdsThemeExtras.semantic.warningContent,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = if (archivedCount > 0) "离线中 · 本地已有 $archivedCount 篇归档" else "当前处于离线状态",
                    style = MaterialTheme.typography.labelLarge,
                    color = MrdsThemeExtras.semantic.warningContent,
                )
            }
            FilledTonalButton(onClick = onOpenDownloads) {
                Text("去已下载")
            }
        }
    }
}

@Composable
private fun SingleColumnFeedList(
    items: List<PostSummary>,
    cardMode: FeedCardMode,
    horizontalPaddingDp: Int,
    hasNextPage: Boolean,
    isLoadingMore: Boolean,
    imageLoader: ArticleImageLoader,
    onPostClick: (PostSummary) -> Unit,
    onLoadNextPage: () -> Unit,
    onReachTop: () -> Unit,
) {
    val listState = rememberLazyListState()
    val shouldLoadMore by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && lastVisible >= total - 4
        }
    }
    val atTop by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
        }
    }
    LaunchedEffect(atTop) {
        if (atTop) onReachTop()
    }
    LaunchedEffect(shouldLoadMore, hasNextPage, isLoadingMore) {
        if (shouldLoadMore && hasNextPage && !isLoadingMore) {
            onLoadNextPage()
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            horizontal = if (cardMode == FeedCardMode.LARGE) 16.dp else horizontalPaddingDp.dp,
            vertical = if (cardMode == FeedCardMode.LARGE) 12.dp else 4.dp,
        ),
        verticalArrangement = if (cardMode == FeedCardMode.LARGE) Arrangement.spacedBy(12.dp) else Arrangement.Top,
    ) {
        itemsIndexed(
            items = items,
            key = { _, item -> item.id },
            contentType = { _, _ -> cardMode },
        ) { index, post ->
            when (cardMode) {
                FeedCardMode.COMPACT -> CompactPostRow(
                    post = post,
                    imageLoader = imageLoader,
                    onClick = { onPostClick(post) },
                    showDivider = index < items.lastIndex,
                )
                FeedCardMode.LARGE -> LargePostCard(
                    post = post,
                    imageLoader = imageLoader,
                    onClick = { onPostClick(post) },
                )
            }
        }
        if (isLoadingMore || hasNextPage) {
            item(key = "__footer__") {
                LoadMoreFooter(
                    isLoadingMore = isLoadingMore,
                    hasNextPage = hasNextPage,
                    onLoadMore = onLoadNextPage,
                )
            }
        }
    }
}

@Composable
private fun MultiColumnFeedGrid(
    columns: Int,
    items: List<PostSummary>,
    cardMode: FeedCardMode,
    horizontalPaddingDp: Int,
    hasNextPage: Boolean,
    isLoadingMore: Boolean,
    imageLoader: ArticleImageLoader,
    onPostClick: (PostSummary) -> Unit,
    onLoadNextPage: () -> Unit,
    onReachTop: () -> Unit,
) {
    val gridState = rememberLazyGridState()
    val shouldLoadMore by remember {
        derivedStateOf {
            val total = gridState.layoutInfo.totalItemsCount
            val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && lastVisible >= total - 4
        }
    }
    val atTop by remember {
        derivedStateOf {
            gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0
        }
    }
    LaunchedEffect(atTop) {
        if (atTop) onReachTop()
    }
    LaunchedEffect(shouldLoadMore, hasNextPage, isLoadingMore) {
        if (shouldLoadMore && hasNextPage && !isLoadingMore) {
            onLoadNextPage()
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = gridState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = horizontalPaddingDp.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(
            items = items,
            key = { it.id },
            contentType = { cardMode },
        ) { post ->
            if (cardMode == FeedCardMode.COMPACT) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                ) {
                    CompactPostRow(
                        post = post,
                        imageLoader = imageLoader,
                        onClick = { onPostClick(post) },
                        showDivider = false,
                    )
                }
            } else {
                LargePostCard(
                    post = post,
                    imageLoader = imageLoader,
                    onClick = { onPostClick(post) },
                )
            }
        }
        if (isLoadingMore || hasNextPage) {
            item(
                key = "__footer__",
                span = { GridItemSpan(columns) },
            ) {
                LoadMoreFooter(
                    isLoadingMore = isLoadingMore,
                    hasNextPage = hasNextPage,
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
    onLoadMore: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (isLoadingMore) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
        } else if (hasNextPage) {
            TextButton(onClick = onLoadMore) {
                Text("加载更多")
            }
        }
    }
}
