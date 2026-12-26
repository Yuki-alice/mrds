package com.app.mrds.feature.search.presentation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.mvi.CollectEffect
import com.app.mrds.core.ui.adaptive.WindowLayout
import com.app.mrds.core.ui.adaptive.rememberWindowLayout
import com.app.mrds.core.ui.component.CollectAppErrors
import com.app.mrds.core.ui.component.EmptyState
import com.app.mrds.core.ui.component.ErrorState
import com.app.mrds.core.ui.component.PostFeedItem
import com.app.mrds.core.ui.component.PostFeedItemStyle
import com.app.mrds.core.ui.component.PostListSkeleton
import com.app.mrds.core.ui.theme.AppShapeTokens
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons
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
    val windowLayout = rememberWindowLayout()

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
        windowLayout = windowLayout,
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
    windowLayout: WindowLayout,
    imageLoader: ArticleImageLoader,
    snackbarHostState: SnackbarHostState,
    onAction: (SearchUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirmClearRecent by remember { mutableStateOf(false) }
    val phone = windowLayout.isCompactWidth
    val sidePad = if (phone) 20.dp else 44.dp

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.widthIn(max = 980.dp).fillMaxWidth()) {
                    SearchTopBar(phone = phone, onBack = { onAction(SearchUiAction.NavigateBack) })
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(Modifier.widthIn(max = 980.dp).fillMaxWidth().fillMaxHeight()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = sidePad, end = sidePad, bottom = 40.dp),
                ) {
                    item(key = "searchbox") {
                        SearchBox(
                            query = state.query,
                            onQueryChange = { onAction(SearchUiAction.QueryChanged(it)) },
                            onSubmit = { onAction(SearchUiAction.SubmitSearch) },
                            onClear = { onAction(SearchUiAction.QueryChanged("")) },
                        )
                        Spacer(Modifier.height(6.dp))
                    }

                    if (state.categories.isNotEmpty()) {
                        item(key = "categories") {
                            SearchCategoryChoices(
                                categories = state.categories,
                                selectedSlug = state.selectedCategorySlug,
                                onSelect = { onAction(SearchUiAction.SelectCategory(it)) },
                            )
                        }
                    }

                    if (state.isLoading) {
                        item(key = "loading") { PostListSkeleton() }
                    } else if (!state.hasSearched) {
                        item(key = "recent_head") {
                            SectionLabel("最近搜索", Modifier.padding(top = 26.dp, bottom = 4.dp))
                        }
                        if (state.recentSearches.isEmpty()) {
                            item(key = "recent_empty") {
                                EmptyState(
                                    title = "输入关键词或选择分类筛选",
                                    subtitle = "按回车或点「搜索」在线检索标题、标签、作者",
                                    icon = AppIcons.Search,
                                )
                            }
                        } else {
                            item(key = "recent_terms") {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    state.recentSearches.forEach { term ->
                                        RecentTerm(
                                            term = term,
                                            onClick = { onAction(SearchUiAction.SelectRecent(term)) },
                                            onRemove = { onAction(SearchUiAction.RemoveRecent(term)) },
                                        )
                                    }
                                }
                            }
                            item(key = "clear_recent") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    TextButton(onClick = { confirmClearRecent = true }) {
                                        Text("清空最近搜索")
                                    }
                                }
                            }
                        }
                    } else if (state.errorMessage != null) {
                        item(key = "error") {
                            ErrorState(
                                message = state.errorMessage,
                                onRetry = { onAction(SearchUiAction.SubmitSearch) },
                            )
                        }
                    } else if (state.results.isEmpty()) {
                        item(key = "empty") {
                            val canLoadMore = state.hasNextPage || state.isLoadingMore
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = if (canLoadMore) "当前已加载页暂无匹配" else "没有找到匹配内容",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    text = if (canLoadMore) {
                                        "更多匹配可能还在后续页，可以继续加载查找"
                                    } else {
                                        "尝试更换关键词或清除分类过滤"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                                when {
                                    state.isLoadingMore -> CircularProgressIndicator(
                                        modifier = Modifier.size(28.dp),
                                        strokeWidth = 2.dp,
                                    )
                                    state.hasNextPage -> FilledTonalButton(
                                        onClick = { onAction(SearchUiAction.LoadNextPage) },
                                    ) {
                                        Text("继续加载")
                                    }
                                }
                            }
                        }
                    } else {
                        item(key = "result_head") {
                            SectionLabel(
                                "${state.results.size} 篇文章",
                                Modifier.padding(top = 26.dp, bottom = 8.dp),
                            )
                        }
                        itemsIndexed(
                            items = state.results,
                            key = { _, item -> item.id },
                            contentType = { _, _ -> "result" },
                        ) { index, post ->
                            PostFeedItem(
                                post = post,
                                imageLoader = imageLoader,
                                onClick = { onAction(SearchUiAction.OpenPost(post)) },
                                style = if (phone) PostFeedItemStyle.PHONE_LIST else PostFeedItemStyle.WIDE_LIST,
                                showDivider = index < state.results.lastIndex,
                            )
                        }
                        if (state.hasNextPage || state.isLoadingMore) {
                            item(key = "more") { SearchLoadMore(state.isLoadingMore) { onAction(SearchUiAction.LoadNextPage) } }
                        }
                    }
                }
            }
        }
    }

    if (confirmClearRecent) {
        AlertDialog(
            onDismissRequest = { confirmClearRecent = false },
            title = { Text("清空最近搜索？") },
            text = { Text("将删除全部最近搜索记录，此操作不可撤销。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearRecent = false
                    onAction(SearchUiAction.ClearRecent)
                }) { Text("清空", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearRecent = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun SearchTopBar(phone: Boolean, onBack: () -> Unit) {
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
            text = "搜索",
            fontSize = if (phone) 22.sp else 28.sp,
            lineHeight = if (phone) 28.sp else 36.sp,
            fontWeight = if (phone) FontWeight(560) else FontWeight(680),
            letterSpacing = if (phone) 0.sp else (-0.5).sp,
            color = colors.onSurface,
            maxLines = 1,
        )
    }
}

@Composable
private fun SearchBox(
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val submitSearch: () -> Unit = {
        keyboardController?.hide()
        onSubmit()
    }
    LaunchedEffect(Unit) {
        try {
            focusRequester.requestFocus()
        } catch (_: Exception) {
            // 截图场景或无窗口环境下允许没有输入焦点。
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(colors.surfaceContainerLow)
            .padding(start = 18.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AppIcon(
            AppIcons.Search,
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = colors.onSurfaceVariant,
        )
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.weight(1f).focusRequester(focusRequester),
            singleLine = true,
            textStyle = TextStyle(color = colors.onSurface, fontSize = 16.sp),
            cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submitSearch() }),
            decorationBox = { innerTextField ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            "搜索标题、作者或频道",
                            color = colors.onSurfaceVariant,
                            fontSize = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerTextField()
                }
            },
        )
        if (query.isNotEmpty()) {
            IconButton(onClick = onClear) {
                AppIcon(AppIcons.Close, contentDescription = "清除", modifier = Modifier.size(18.dp))
            }
        }
        TextButton(
            onClick = submitSearch,
            contentPadding = PaddingValues(horizontal = 12.dp),
        ) {
            Text("搜索")
        }
    }
}

@Composable
private fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        color = MaterialTheme.colorScheme.primary,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight(610),
    )
}

@Composable
private fun RecentTerm(term: String, onClick: () -> Unit, onRemove: () -> Unit) {
    Row(
        modifier = Modifier.padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AssistChip(
            onClick = onClick,
            label = { Text(term, maxLines = 1) },
            shape = AppShapeTokens.pill,
        )
        Spacer(Modifier.size(4.dp))
        IconButton(onClick = onRemove) {
            AppIcon(AppIcons.Close, contentDescription = "删除 $term", modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun SearchCategoryChoices(
    categories: List<com.app.mrds.core.model.Category>,
    selectedSlug: String?,
    onSelect: (String?) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryChoice("全部分类", selectedSlug == null) { onSelect(null) }
        categories.forEach { cat ->
            CategoryChoice(cat.name, selectedSlug == cat.slug) { onSelect(cat.slug) }
        }
    }
}

@Composable
private fun CategoryChoice(name: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(name, maxLines = 1) },
        shape = AppShapeTokens.pill,
        border = if (selected) null else BorderStroke(1.dp, colors.outline),
    )
}

@Composable
private fun SearchLoadMore(loadingMore: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (loadingMore) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
        } else {
            TextButton(onClick = onClick) { Text("加载更多") }
        }
    }
}
