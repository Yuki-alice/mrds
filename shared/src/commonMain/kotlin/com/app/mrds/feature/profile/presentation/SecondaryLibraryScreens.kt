package com.app.mrds.feature.profile.presentation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.mrds.core.domain.LibraryRepository
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.LibraryPost
import com.app.mrds.core.ui.component.EmptyState
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons
import kotlin.time.Clock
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
        emptySubtitle = "阅读帖子时点击「收藏」按钮即可加入这里",
        itemsFlow = libraryRepository.getFavoritesStream(),
        imageLoader = imageLoader,
        onBack = onBack,
        onOpenPost = onOpenPost,
        timeOf = { it.favoriteAt?.toEpochMilliseconds() },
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
        timeOf = { it.watchLaterAt?.toEpochMilliseconds() },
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
        timeOf = { it.lastOpenedAt?.toEpochMilliseconds() },
        groupedByDay = true,
        clearActionLabel = "清空",
        onClearAll = { scope.launch { libraryRepository.clearHistory() } },
    )
}

@Composable
private fun SecondaryLibraryHost(
    title: String,
    emptyTitle: String,
    emptySubtitle: String,
    itemsFlow: Flow<List<LibraryPost>>,
    imageLoader: ArticleImageLoader,
    onBack: () -> Unit,
    onOpenPost: (postId: String, title: String, coverUrl: String?) -> Unit,
    timeOf: (LibraryPost) -> Long?,
    groupedByDay: Boolean = false,
    clearActionLabel: String? = null,
    onClearAll: (() -> Unit)? = null,
) {
    val items by itemsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    var confirmClear by remember { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = if (query.isBlank()) items else items.filter { post ->
        post.title.contains(query, ignoreCase = true) ||
            post.author.orEmpty().contains(query, ignoreCase = true) ||
            post.categories.any { it.contains(query, ignoreCase = true) }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(66.dp)
                    .padding(start = 4.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    AppIcon(AppIcons.ArrowBack, contentDescription = "返回", modifier = Modifier.size(24.dp))
                }
                Text(
                    title,
                    Modifier.weight(1f),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (clearActionLabel != null && onClearAll != null && items.isNotEmpty()) {
                    TextButton(onClick = { confirmClear = true }) {
                        Text(clearActionLabel, fontSize = 14.sp)
                    }
                }
                IconButton(onClick = { searching = !searching; if (!searching) query = "" }) {
                    AppIcon(AppIcons.Search, contentDescription = if (searching) "关闭搜索" else "搜索")
                }
            }
            if (searching) {
                Box(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        decorationBox = { inner ->
                            if (query.isEmpty()) {
                                Text("搜索$title", fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            inner()
                        },
                    )
                }
            }
            if (filtered.isEmpty()) {
                EmptyState(
                    title = emptyTitle,
                    subtitle = emptySubtitle,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    LazyColumn(
                        modifier = Modifier.widthIn(max = 840.dp).fillMaxSize().padding(horizontal = 20.dp),
                    ) {
                        if (groupedByDay) {
                            val grouped = groupHistoryByDay(filtered, Clock.System.now().toEpochMilliseconds())
                            grouped.forEach { (label, groupItems) ->
                                item(key = "head-$label") {
                                    Text(
                                        label,
                                        modifier = Modifier.padding(top = 24.dp, bottom = 6.dp),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                items(groupItems, key = { it.postId }) { post ->
                                    LibraryPostRow(
                                        post = post,
                                        imageLoader = imageLoader,
                                        timeMillis = timeOf(post),
                                        wide = false,
                                        showBookmark = false,
                                        onClick = { onOpenPost(post.postId, post.title, post.coverUrl) },
                                    )
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                            }
                        } else {
                            items(filtered, key = { it.postId }) { post ->
                                LibraryPostRow(
                                    post = post,
                                    imageLoader = imageLoader,
                                    timeMillis = timeOf(post),
                                    wide = false,
                                    showBookmark = false,
                                    onClick = { onOpenPost(post.postId, post.title, post.coverUrl) },
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                        item { Box(Modifier.height(32.dp)) }
                    }
                }
            }
        }
    }

    if (confirmClear && onClearAll != null) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清空${title}？") },
            text = { Text("将删除全部${title}记录，此操作不可撤销。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    onClearAll()
                }) { Text("清空", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("取消") }
            },
        )
    }
}
