package com.app.mrds.feature.search.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.mvi.CollectEffect
import com.app.mrds.core.ui.component.CollectAppErrors
import com.app.mrds.core.ui.component.CompactPostRow
import com.app.mrds.core.ui.component.MrdsEmptyState
import com.app.mrds.core.ui.component.MrdsErrorState
import com.app.mrds.core.ui.component.PostListSkeleton
import com.app.mrds.core.ui.icon.MrdsIcons
import com.app.mrds.core.ui.theme.MrdsThemeExtras
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
internal fun SearchRoute(
    initialQuery: String,
    onBack: () -> Unit,
    onOpenPost: (postId: String, title: String, coverUrl: String?) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SearchViewModel = koinViewModel(parameters = { parametersOf(initialQuery) }),
    imageLoader: ArticleImageLoader = koinInject(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    CollectAppErrors(
        errors = viewModel.errors,
        snackbarHostState = snackbarHostState,
    )

    CollectEffect(viewModel.effect) { effect ->
        when (effect) {
            SearchUiEffect.Back -> onBack()
            is SearchUiEffect.NavigateToDetail -> onOpenPost(effect.postId, effect.title, effect.coverUrl)
        }
    }

    SearchScreen(
        state = state,
        imageLoader = imageLoader,
        snackbarHostState = snackbarHostState,
        onAction = viewModel::onAction,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun SearchScreen(
    state: SearchUiState,
    imageLoader: ArticleImageLoader,
    snackbarHostState: SnackbarHostState,
    onAction: (SearchUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { onAction(SearchUiAction.NavigateBack) }) {
                        Icon(MrdsIcons.ArrowBack, contentDescription = "返回")
                    }
                },
                title = {
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = { onAction(SearchUiAction.QueryChanged(it)) },
                        placeholder = { Text("搜索文章、标签、作者") },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onAction(SearchUiAction.SubmitSearch) }),
                        trailingIcon = {
                            if (state.query.isNotEmpty()) {
                                IconButton(onClick = { onAction(SearchUiAction.QueryChanged("")) }) {
                                    Icon(MrdsIcons.Close, contentDescription = "清除")
                                }
                            } else {
                                IconButton(onClick = { onAction(SearchUiAction.SubmitSearch) }) {
                                    Icon(MrdsIcons.Search, contentDescription = "搜索")
                                }
                            }
                        },
                    )
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (state.categories.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "__all__") {
                        FilterChip(
                            selected = state.selectedCategorySlug == null,
                            onClick = { onAction(SearchUiAction.SelectCategory(null)) },
                            label = { Text("全部分类") },
                        )
                    }
                    items(state.categories, key = { it.slug }) { cat ->
                        FilterChip(
                            selected = state.selectedCategorySlug == cat.slug,
                            onClick = { onAction(SearchUiAction.SelectCategory(cat.slug)) },
                            label = { Text(cat.name) },
                        )
                    }
                }
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MrdsThemeExtras.semantic.hairlineDivider,
                )
            }

            when {
                state.isLoading -> PostListSkeleton()
                !state.hasSearched -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (state.recentSearches.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("最近搜索", style = MaterialTheme.typography.titleSmall)
                                TextButton(onClick = { onAction(SearchUiAction.ClearRecent) }) {
                                    Text("清空")
                                }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                state.recentSearches.forEach { term ->
                                    InputChip(
                                        selected = false,
                                        onClick = { onAction(SearchUiAction.SelectRecent(term)) },
                                        label = { Text(term) },
                                        trailingIcon = {
                                            IconButton(
                                                onClick = { onAction(SearchUiAction.RemoveRecent(term)) },
                                                modifier = Modifier.size(18.dp),
                                            ) {
                                                Icon(
                                                    MrdsIcons.Close,
                                                    contentDescription = "删除",
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            }
                                        },
                                    )
                                }
                            }
                        } else {
                            MrdsEmptyState(
                                title = "输入关键词或选择分类筛选",
                                subtitle = "支持按标题、标签、作者实时检索在线内容",
                                icon = MrdsIcons.Search,
                            )
                        }
                    }
                }
                state.errorMessage != null -> {
                    MrdsErrorState(
                        message = state.errorMessage,
                        onRetry = { onAction(SearchUiAction.SubmitSearch) },
                    )
                }
                state.results.isEmpty() -> {
                    MrdsEmptyState(
                        title = "没有找到匹配内容",
                        subtitle = "尝试更换关键词或清除分类过滤",
                        icon = MrdsIcons.Search,
                    )
                }
                else -> {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        itemsIndexed(
                            items = state.results,
                            key = { _, item -> item.id },
                        ) { index, post ->
                            CompactPostRow(
                                post = post,
                                imageLoader = imageLoader,
                                onClick = { onAction(SearchUiAction.OpenPost(post)) },
                                showDivider = index < state.results.lastIndex,
                            )
                        }
                        if (state.hasNextPage || state.isLoadingMore) {
                            item(key = "__more__") {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (state.isLoadingMore) {
                                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                                    } else {
                                        TextButton(onClick = { onAction(SearchUiAction.LoadNextPage) }) {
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
