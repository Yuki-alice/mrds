package com.app.mrds.feature.download.presentation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.mrds.core.domain.ArchiveFileSystem
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.DownloadState
import com.app.mrds.core.model.DownloadTask
import com.app.mrds.core.model.DownloadedMediaItem
import com.app.mrds.core.model.OfflineArchive
import com.app.mrds.core.mvi.CollectEffect
import com.app.mrds.core.ui.adaptive.PaneBackHandler
import com.app.mrds.core.ui.adaptive.WindowLayout
import com.app.mrds.core.ui.adaptive.rememberWindowLayout
import com.app.mrds.core.ui.component.CollectAppErrors
import com.app.mrds.core.ui.component.EmptyState
import com.app.mrds.core.ui.component.formatBytes
import com.app.mrds.core.ui.theme.AppShapeTokens
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

@Composable
internal fun DownloadRoute(
    onOpenPost: (postId: String, title: String) -> Unit,
    onOpenMedia: (postId: String, mediaId: String, isVideo: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DownloadViewModel = koinViewModel(),
    files: ArchiveFileSystem = koinInject(),
    loader: ArticleImageLoader = koinInject(),
    onOpenDownloadSettings: (() -> Unit)? = null,
    onOpenStorage: (() -> Unit)? = null,
    onDetailVisibilityChanged: (Boolean) -> Unit = {},
    windowLayout: WindowLayout? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val availableBytes by produceState<Long?>(initialValue = null, files) {
        value = files.availableStorageBytes()
    }

    CollectAppErrors(errors = viewModel.errors, snackbarHostState = snackbarHostState)

    CollectEffect(viewModel.effect) { effect ->
        when (effect) {
            is DownloadUiEffect.NavigateToDetail -> onOpenPost(effect.postId, effect.title)
            is DownloadUiEffect.NavigateToMedia -> onOpenMedia(effect.postId, effect.mediaId, effect.isVideo)
            is DownloadUiEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
        }
    }

    DownloadScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onAction = viewModel::onAction,
        thumbnail = { ArchiveThumbnail(it, files, loader) },
        availableBytes = availableBytes,
        onOpenDownloadSettings = onOpenDownloadSettings,
        onOpenStorage = onOpenStorage,
        onDetailVisibilityChanged = onDetailVisibilityChanged,
        modifier = modifier,
        windowLayout = windowLayout,
    )
}

private sealed interface DownloadDialog {
    data class ConfirmDeleteArchive(val postId: String) : DownloadDialog
    data class ConfirmRemoveTask(val taskId: String) : DownloadDialog
}

/** 宽屏两栏的阈值：扣掉导航轨后的内容宽度低于它时退回单列逐级进入。 */
private val TwoPaneMinContentWidthDp = 960

internal fun downloadLeftPaneWidthDp(contentWidthDp: Int): Int =
    (contentWidthDp * 44 / 100).coerceIn(420, 550)

@Composable
internal fun DownloadScreen(
    state: DownloadUiState,
    snackbarHostState: SnackbarHostState,
    onAction: (DownloadUiAction) -> Unit,
    modifier: Modifier = Modifier,
    thumbnail: @Composable (String) -> Unit = {},
    availableBytes: Long? = null,
    onOpenDownloadSettings: (() -> Unit)? = null,
    onOpenStorage: (() -> Unit)? = null,
    onDetailVisibilityChanged: (Boolean) -> Unit = {},
    windowLayout: WindowLayout? = null,
) {
    val layout = windowLayout ?: rememberWindowLayout()
    val phone = layout.isCompactWidth
    val twoPane = !phone && layout.contentWidthDp >= TwoPaneMinContentWidthDp
    val leftPaneWidth = downloadLeftPaneWidthDp(layout.contentWidthDp).dp

    var selectedPostId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedTaskId by rememberSaveable { mutableStateOf<String?>(null) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<DownloadDialog?>(null) }
    var showStorage by remember { mutableStateOf(false) }
    var showSettingsHint by remember { mutableStateOf(false) }

    val visibleArchives = remember(state.archives, state.mediaFilter, state.sort, state.localQuery) {
        filterDownloadedArchives(state.archives, state.mediaFilter, state.sort, state.localQuery)
    }
    val visibleTasks = remember(state.activeTasks, state.localQuery) {
        val q = state.localQuery.trim()
        if (q.isEmpty()) state.activeTasks else state.activeTasks.filter { it.title.contains(q, ignoreCase = true) }
    }

    val downloaded = state.activeTab == DownloadTopTab.DOWNLOADED
    val chosenPost = if (downloaded) {
        visibleArchives.firstOrNull { it.postId == selectedPostId }
            ?: if (twoPane) visibleArchives.firstOrNull() else null
    } else null
    val chosenTask = if (!downloaded) {
        visibleTasks.firstOrNull { it.taskId == selectedTaskId }
            ?: if (twoPane) visibleTasks.firstOrNull() else null
    } else null

    // 手机上进到离线内容/任务详情时，外层要隐藏底部导航（定稿 phone-local / phone-queue 无底栏）。
    val singlePaneDetailVisible = !twoPane && (chosenPost != null || chosenTask != null)
    LaunchedEffect(singlePaneDetailVisible) { onDetailVisibilityChanged(singlePaneDetailVisible) }
    PaneBackHandler(singlePaneDetailVisible) {
        if (downloaded) selectedPostId = null else selectedTaskId = null
    }

    val downloadedListState = rememberLazyListState()
    val queueListState = rememberLazyListState()
    val listState = if (downloaded) downloadedListState else queueListState

    // Index once per archive change, not once per visible row on every download progress update.
    val covers = remember(state.images) { state.images.firstMediaByPost() }
    val videos = remember(state.videos) { state.videos.firstMediaByPost() }

    Box(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)
            .then(if (singlePaneDetailVisible || !phone) Modifier.navigationBarsPadding() else Modifier),
    ) {
        Row(Modifier.fillMaxSize()) {
            if (!singlePaneDetailVisible) {
                Box(if (twoPane) Modifier.width(leftPaneWidth).fillMaxHeight() else Modifier.fillMaxSize()) {
                    DownloadListContent(
                        state, visibleArchives, visibleTasks, listState,
                        covers = covers,
                        compact = phone, twoPane = twoPane,
                        selectedPostId = chosenPost?.postId, selectedTaskId = chosenTask?.taskId,
                        searchOpen = searchOpen, thumbnail = thumbnail, availableBytes = availableBytes,
                        onAction = onAction,
                        onSelectPost = { selectedPostId = it },
                        onSelectTask = { selectedTaskId = it },
                        onSearchToggle = {
                            searchOpen = !searchOpen
                            if (!searchOpen) onAction(DownloadUiAction.QueryChanged(""))
                        },
                        onSettingsClick = { if (onOpenDownloadSettings != null) onOpenDownloadSettings() else showSettingsHint = true },
                        onUsageClick = { if (onOpenStorage != null) onOpenStorage() else showStorage = true },
                        onRequestDelete = { dialog = DownloadDialog.ConfirmDeleteArchive(it) },
                        onRequestRemoveTask = { dialog = DownloadDialog.ConfirmRemoveTask(it) },
                    )
                }
            }
            if (twoPane) {
                Box(Modifier.width(1.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant))
            }
            if (twoPane || singlePaneDetailVisible) {
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    when {
                        chosenPost != null -> key(chosenPost.postId) {
                            val cover = covers[chosenPost.postId]
                            OfflineDetailPane(
                                post = chosenPost,
                                compact = !twoPane,
                                thumbnail = thumbnail,
                                coverPath = cover?.relativePath,
                                firstImageMediaId = cover?.mediaId,
                                firstVideoMediaId = videos[chosenPost.postId]?.mediaId,
                                onBack = if (twoPane) null else ({ selectedPostId = null }),
                                onAction = onAction,
                                onRequestDelete = { dialog = DownloadDialog.ConfirmDeleteArchive(chosenPost.postId) },
                                onReconcile = { onAction(DownloadUiAction.ReconcileAll) },
                            )
                        }
                        chosenTask != null -> key(chosenTask.taskId) {
                            TaskDetailPane(
                                task = chosenTask,
                                compact = !twoPane,
                                thumbnail = thumbnail,
                                coverPath = covers[chosenTask.postId]?.relativePath,
                                onBack = if (twoPane) null else ({ selectedTaskId = null }),
                                onAction = onAction,
                                onRequestRemove = { dialog = DownloadDialog.ConfirmRemoveTask(chosenTask.taskId) },
                            )
                        }
                        else -> EmptyState(
                            title = if (downloaded) "选择一条下载查看内容" else "暂无下载任务",
                            icon = AppIcons.Download,
                        )
                    }
                }
            }
        }
        SnackbarHost(
            snackbarHostState,
            Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
        )
    }

    when (val d = dialog) {
        is DownloadDialog.ConfirmDeleteArchive -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("删除本地内容？") },
            text = { Text("这篇文章和归档内的图片、视频将从本机删除。") },
            confirmButton = {
                TextButton(onClick = {
                    onAction(DownloadUiAction.DeleteArchive(d.postId))
                    if (selectedPostId == d.postId) selectedPostId = null
                    dialog = null
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("取消") } },
        )
        is DownloadDialog.ConfirmRemoveTask -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("移除下载任务？") },
            text = { Text("未完成的下载将停止，并从队列移除。") },
            confirmButton = {
                TextButton(onClick = {
                    onAction(DownloadUiAction.RemoveTask(d.taskId))
                    if (selectedTaskId == d.taskId) selectedTaskId = null
                    dialog = null
                }) { Text("移除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("取消") } },
        )
        null -> Unit
    }

    if (showStorage) {
        AlertDialog(
            onDismissRequest = { showStorage = false },
            title = { Text("存储信息") },
            text = {
                Column {
                    Text("已下载 ${state.downloadedCount} 项 · 已用 ${formatBytes(state.totalDownloadedBytes)}")
                    Spacer(Modifier.height(6.dp))
                    Text(if (availableBytes != null) "本机可用 ${formatBytes(availableBytes)}" else "本机可用空间暂不可用")
                }
            },
            confirmButton = { TextButton(onClick = { showStorage = false }) { Text("好") } },
        )
    }
    if (showSettingsHint) {
        AlertDialog(
            onDismissRequest = { showSettingsHint = false },
            title = { Text("下载设置") },
            text = { Text("下载设置位于「我的 → 设置 → 下载设置」。") },
            confirmButton = { TextButton(onClick = { showSettingsHint = false }) { Text("好") } },
        )
    }
}

private fun List<DownloadedMediaItem>.firstMediaByPost(): Map<String, DownloadedMediaItem> =
    buildMap {
        for (item in this@firstMediaByPost) {
            if (item.postId !in this) put(item.postId, item)
        }
    }

@Composable
private fun DownloadListContent(
    state: DownloadUiState,
    visibleArchives: List<OfflineArchive>,
    visibleTasks: List<DownloadTask>,
    listState: LazyListState,
    covers: Map<String, DownloadedMediaItem>,
    compact: Boolean,
    twoPane: Boolean,
    selectedPostId: String?,
    selectedTaskId: String?,
    searchOpen: Boolean,
    thumbnail: @Composable (String) -> Unit,
    availableBytes: Long?,
    onAction: (DownloadUiAction) -> Unit,
    onSelectPost: (String) -> Unit,
    onSelectTask: (String) -> Unit,
    onSearchToggle: () -> Unit,
    onSettingsClick: () -> Unit,
    onUsageClick: () -> Unit,
    onRequestDelete: (String) -> Unit,
    onRequestRemoveTask: (String) -> Unit,
) {
    val downloaded = state.activeTab == DownloadTopTab.DOWNLOADED
    val queueSummary = summarizeDownloadTasks(state.activeTasks)
    Column(Modifier.fillMaxSize()) {
        DownloadTopBar(compact, onSearchToggle, onSettingsClick)
        DownloadTabsRow(
            activeTab = state.activeTab,
            downloadedCount = state.downloadedCount,
            // Count matches the total rows in the queue list; status breakdown is shown right below.
            activeCount = state.activeTasks.size,
            compact = compact,
            onSelect = { onAction(DownloadUiAction.SelectTab(it)) },
        )
        if (searchOpen) {
            DownloadSearchBox(
                value = state.localQuery,
                compact = compact,
                onValueChange = { onAction(DownloadUiAction.QueryChanged(it)) },
            )
        }
        if (downloaded) {
            DownloadedFilterBar(
                filter = state.mediaFilter,
                sort = state.sort,
                isReconciling = state.isReconciling,
                compact = compact,
                onFilter = { onAction(DownloadUiAction.SelectFilter(it)) },
                onSort = { onAction(DownloadUiAction.SortChanged(it)) },
                onReconcile = { onAction(DownloadUiAction.ReconcileAll) },
            )
        } else if (visibleTasks.isNotEmpty() || state.activeTasks.isNotEmpty()) {
            QueueSummaryBanner(
                summary = queueSummary,
                onRetryFailed = {
                    state.activeTasks
                        .filter { it.state == DownloadState.FAILED }
                        .forEach { onAction(DownloadUiAction.RetryTask(it.taskId)) }
                },
            )
            QueueToolbar(summary = queueSummary, compact = compact, onAction = onAction)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (downloaded) {
                if (visibleArchives.isEmpty()) {
                    val searching = state.localQuery.isNotBlank()
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        EmptyState(
                            title = when {
                                searching -> "没有匹配的下载"
                                state.mediaFilter != DownloadedMediaFilter.ALL -> "还没有${state.mediaFilter.label}下载"
                                else -> "还没有下载"
                            },
                            subtitle = if (searching) "试试其他关键词或切换类型" else "在文章中点击下载，即可离线查看",
                            icon = if (searching) AppIcons.Search else AppIcons.Download,
                            actionLabel = if (searching) "清除搜索" else null,
                            onAction = if (searching) ({ onAction(DownloadUiAction.QueryChanged("")) }) else null,
                        )
                    }
                } else {
                    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                        items(visibleArchives, key = { it.postId }, contentType = { "archive" }) { post ->
                            DownloadedFileRow(
                                post = post,
                                compact = compact,
                                selected = twoPane && post.postId == selectedPostId,
                                coverPath = covers[post.postId]?.relativePath,
                                thumbnail = thumbnail,
                                onClick = { onSelectPost(post.postId) },
                                onOpenPost = { onAction(DownloadUiAction.OpenPost(post.postId, post.title)) },
                                onRequestDelete = { onRequestDelete(post.postId) },
                                onReconcile = { onAction(DownloadUiAction.ReconcileAll) },
                            )
                        }
                    }
                }
            } else {
                if (visibleTasks.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        EmptyState(
                            title = if (state.localQuery.isNotBlank()) "没有匹配的下载任务" else "没有进行中的任务",
                            subtitle = "已保存的内容可以在「已下载」中查看",
                            icon = AppIcons.CheckCircle,
                        )
                    }
                } else {
                    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                        items(visibleTasks, key = { it.taskId }, contentType = { "task" }) { task ->
                            DownloadTaskRow(
                                task = task,
                                compact = compact,
                                selected = twoPane && task.taskId == selectedTaskId,
                                coverPath = covers[task.postId]?.relativePath,
                                thumbnail = thumbnail,
                                onClick = { onSelectTask(task.taskId) },
                                onAction = onAction,
                            )
                        }
                    }
                }
            }
        }
        DownloadUsageBar(
            usedBytes = state.totalDownloadedBytes,
            availableBytes = availableBytes,
            compact = compact,
            onClick = onUsageClick,
        )
    }
}

@Composable
private fun DownloadTopBar(compact: Boolean, onSearch: () -> Unit, onSettings: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding()
            .height(if (compact) 66.dp else 88.dp)
            .padding(start = if (compact) 20.dp else 30.dp, end = if (compact) 8.dp else 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "下载中心",
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = if (compact) 26.sp else 28.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp,
        )
        IconButton(onClick = onSearch) {
            AppIcon(AppIcons.Search, contentDescription = "搜索下载内容", tint = MaterialTheme.colorScheme.onSurface)
        }
        IconButton(onClick = onSettings) {
            AppIcon(AppIcons.Settings, contentDescription = "下载设置", tint = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
internal fun DownloadTabsRow(
    activeTab: DownloadTopTab,
    downloadedCount: Int,
    activeCount: Int,
    compact: Boolean,
    onSelect: (DownloadTopTab) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column {
        Row(
            Modifier.fillMaxWidth().selectableGroup().height(50.dp).padding(horizontal = if (compact) 24.dp else 30.dp),
        ) {
            DownloadTopTab.entries.forEach { tab ->
                val active = tab == activeTab
                val count = if (tab == DownloadTopTab.DOWNLOADED) downloadedCount else activeCount
                Box(
                    Modifier.weight(1f).fillMaxSize().selectable(
                        selected = active,
                        onClick = { onSelect(tab) },
                        role = Role.Tab,
                    ),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            tab.label,
                            color = if (active) colors.primary else colors.onSurfaceVariant,
                            fontSize = 15.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        )
                        Text(
                            count.toString(),
                            color = if (active) colors.primary else colors.onSurfaceVariant,
                            fontSize = 15.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                    if (active) {
                        Box(
                            Modifier.align(Alignment.BottomCenter).width(84.dp).height(3.dp)
                                .background(colors.primary, RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)),
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = colors.outlineVariant)
    }
}

@Composable
private fun DownloadSearchBox(value: String, compact: Boolean, onValueChange: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val focusRequester = remember { FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        try {
            focusRequester.requestFocus()
        } catch (_: Exception) {
            // 无输入焦点环境（预览/无窗口）下忽略。
        }
    }
    Row(
        Modifier.fillMaxWidth()
            .padding(horizontal = if (compact) 20.dp else 30.dp)
            .padding(top = 15.dp)
            .height(50.dp)
            .background(colors.surfaceContainerLow, RoundedCornerShape(28.dp))
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(AppIcons.Search, null, Modifier.size(22.dp), tint = colors.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(fontSize = 16.sp, color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary),
            modifier = Modifier.weight(1f).focusRequester(focusRequester),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text("搜索下载内容", color = colors.onSurfaceVariant, fontSize = 16.sp)
                    }
                    inner()
                }
            },
        )
        if (value.isNotEmpty()) {
            IconButton(onClick = { onValueChange("") }, modifier = Modifier.size(40.dp)) {
                AppIcon(AppIcons.Close, contentDescription = "清除搜索", tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun DownloadedFilterBar(
    filter: DownloadedMediaFilter,
    sort: DownloadSort,
    isReconciling: Boolean,
    compact: Boolean,
    onFilter: (DownloadedMediaFilter) -> Unit,
    onSort: (DownloadSort) -> Unit,
    onReconcile: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = if (compact) 56.dp else 64.dp)
            .padding(horizontal = if (compact) 20.dp else 30.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DownloadedMediaFilter.entries.forEach { entry ->
                FilterPill(entry.label, entry == filter) { onFilter(entry) }
            }
        }
        IconButton(
            onClick = onReconcile,
            enabled = !isReconciling,
            modifier = Modifier.size(44.dp),
        ) {
            if (isReconciling) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                AppIcon(AppIcons.CheckCircle, contentDescription = "校验完整性", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        SortMenu(sort, onSort)
    }
}

@Composable
internal fun FilterPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        shape = AppShapeTokens.pill,
        border = if (selected) null else BorderStroke(1.dp, colors.outline),
    )
}

@Composable
private fun SortMenu(sort: DownloadSort, onSort: (DownloadSort) -> Unit) {
    val colors = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            AppIcon(AppIcons.SwapVert, contentDescription = "排序", tint = colors.onSurface)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DownloadSort.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.label) },
                    trailingIcon = { if (option == sort) AppIcon(AppIcons.Check, null) },
                    onClick = { open = false; onSort(option) },
                )
            }
        }
    }
}

@Composable
private fun QueueSummaryBanner(summary: QueueSummary, onRetryFailed: () -> Unit) {
    if (summary.failed == 0 && summary.paused == 0) return
    val colors = MaterialTheme.colorScheme
    val isError = summary.failed > 0
    val label = buildList {
        if (summary.failed > 0) add("${summary.failed} 个任务失败")
        if (summary.paused > 0) add("${summary.paused} 个已暂停")
    }.joinToString(" · ")
    Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)) {
        Surface(
            shape = AppShapeTokens.card,
            color = if (isError) colors.errorContainer else colors.surfaceContainerLow,
            contentColor = if (isError) colors.onErrorContainer else colors.onSurface,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, Modifier.weight(1f), fontSize = 13.sp)
                if (isError) {
                    TextButton(
                        onClick = onRetryFailed,
                        modifier = Modifier.heightIn(min = 44.dp),
                    ) {
                        Text("全部重试", fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueToolbar(summary: QueueSummary, compact: Boolean, onAction: (DownloadUiAction) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().heightIn(min = if (compact) 56.dp else 60.dp)
            .padding(horizontal = if (compact) 20.dp else 30.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            buildString {
                append("${summary.activeTransfers} 个传输中")
                if (summary.cancelled > 0) append(" · ${summary.cancelled} 个已取消")
            },
            Modifier.weight(1f),
            color = colors.onSurface,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
        )
        TextButton(
            onClick = {
                onAction(if (summary.activeTransfers > 0) DownloadUiAction.PauseAll else DownloadUiAction.ResumeAll)
            },
            modifier = Modifier.heightIn(min = 44.dp),
        ) {
            Text(if (summary.activeTransfers > 0) "全部暂停" else "全部继续", fontSize = 14.sp)
        }
    }
}

@Composable
private fun DownloadUsageBar(usedBytes: Long, availableBytes: Long?, compact: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val used = usedBytes.coerceAtLeast(0L)
    val available = availableBytes?.coerceAtLeast(0L)
    val fraction = if (available != null && used + available > 0L) {
        (used.toDouble() / (used + available).toDouble()).toFloat().coerceIn(0f, 1f)
    } else {
        null
    }
    Box(Modifier.fillMaxWidth().padding(horizontal = if (compact) 16.dp else 24.dp, vertical = 8.dp)) {
        Surface(
            onClick = onClick,
            shape = AppShapeTokens.card,
            color = colors.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(AppIcons.Folder, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        buildString {
                            append("已用 ${formatBytes(used)}")
                            if (available != null) append(" · 可用 ${formatBytes(available)}")
                            fraction?.let { append(" · ${((it * 100f) + 0.5f).toInt()}%") }
                        },
                        Modifier.weight(1f),
                        color = colors.onSurfaceVariant,
                        fontSize = if (compact) 12.sp else 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    AppIcon(AppIcons.ChevronRight, null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
                }
                if (fraction != null) {
                    val currentFraction = fraction
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { currentFraction },
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(AppShapeTokens.pill),
                    )
                }
            }
        }
    }
}

internal fun filterDownloadedArchives(
    archives: List<OfflineArchive>,
    filter: DownloadedMediaFilter,
    sort: DownloadSort,
    query: String,
): List<OfflineArchive> {
    val q = query.trim()
    return archives
        .asSequence()
        .filter { filter.matches(it) }
        .filter { archive ->
            q.isEmpty() ||
                archive.title.contains(q, ignoreCase = true) ||
                archive.author.orEmpty().contains(q, ignoreCase = true) ||
                archive.tags.any { it.contains(q, ignoreCase = true) }
        }
        .toList()
        .let { list ->
            when (sort) {
                DownloadSort.RECENT -> list.sortedByDescending { it.archivedAt }
                DownloadSort.SIZE -> list.sortedByDescending { it.totalBytes }
                DownloadSort.TITLE -> list.sortedBy { it.title }
            }
        }
}
