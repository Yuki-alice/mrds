package com.app.mrds.feature.search.presentation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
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
import com.app.mrds.core.ui.component.PostListRow
import com.app.mrds.core.ui.component.PostListSkeleton
import com.app.mrds.core.ui.component.PostRowStyle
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
                Box(Modifier.fillMaxWidth().widthIn(max = 980.dp)) {
                    SearchTopBar(phone = phone, onBack = { onAction(SearchUiAction.NavigateBack) })
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(Modifier.fillMaxWidth().widthIn(max = 980.dp).fillMaxHeight()) {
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
                                    subtitle = "支持按标题、标签、作者实时检索在线内容",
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
                            EmptyState(
                                title = "没有找到匹配内容",
                                subtitle = "尝试更换关键词或清除分类过滤",
                                icon = AppIcons.Search,
                            )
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
                            PostListRow(
                                post = post,
                                imageLoader = imageLoader,
                                onClick = { onAction(SearchUiAction.OpenPost(post)) },
                                style = if (phone) PostRowStyle.PHONE_PAGE else PostRowStyle.WIDE_PAGE,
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(colors.surfaceContainerLow)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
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
            modifier = Modifier.weight(1f),
            singleLine = true,
            textStyle = TextStyle(color = colors.onSurface, fontSize = 16.sp),
            cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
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
            IconButton(onClick = onClear, modifier = Modifier.size(24.dp)) {
                AppIcon(AppIcons.Close, contentDescription = "清除", modifier = Modifier.size(18.dp))
            }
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
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = colors.surfaceContainerHigh,
        contentColor = colors.onSurface,
        modifier = Modifier.padding(top = 6.dp),
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(term, fontSize = 14.sp, maxLines = 1)
            IconButton(onClick = onRemove, modifier = Modifier.size(24.dp)) {
                AppIcon(AppIcons.Close, contentDescription = "删除", modifier = Modifier.size(14.dp))
            }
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
    Surface(
        onClick = onClick,
        shape = if (selected) RoundedCornerShape(24.dp) else RoundedCornerShape(10.dp),
        color = if (selected) colors.primaryContainer else colors.surface,
        contentColor = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
        border = if (selected) null else BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Row(
            modifier = Modifier.height(34.dp).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (selected) AppIcon(AppIcons.CheckCircle, null, Modifier.size(16.dp))
            Text(name, fontSize = 14.sp, fontWeight = if (selected) FontWeight(600) else FontWeight(400), maxLines = 1)
        }
    }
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
