package com.app.mrds.feature.download.presentation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.mrds.core.model.ArchiveAssetKind
import com.app.mrds.core.model.DownloadState
import com.app.mrds.core.model.DownloadTask
import com.app.mrds.core.model.DownloadedMediaItem
import com.app.mrds.core.model.OfflineArchive
import com.app.mrds.core.mvi.CollectEffect
import com.app.mrds.core.ui.component.CollectAppErrors
import com.app.mrds.core.ui.component.MrdsEmptyState
import com.app.mrds.core.ui.component.formatBytes
import com.app.mrds.core.ui.icon.MrdsIcons
import com.app.mrds.core.ui.theme.MrdsThemeExtras
import org.koin.compose.viewmodel.koinViewModel

@Composable
internal fun DownloadRoute(
    onOpenPost: (postId: String, title: String) -> Unit,
    onOpenMedia: (postId: String, mediaId: String, isVideo: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DownloadViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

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
        modifier = modifier,
    )
}

@Composable
internal fun DownloadScreen(
    state: DownloadUiState,
    snackbarHostState: SnackbarHostState,
    onAction: (DownloadUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollStates = rememberSaveableStateHolder()
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "下载管理",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        IconButton(
                            onClick = { onAction(DownloadUiAction.ReconcileAll) },
                            enabled = !state.isReconciling,
                        ) {
                            Icon(MrdsIcons.Refresh, contentDescription = "校验完整性")
                        }
                    }

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        DownloadTopTab.entries.forEachIndexed { index, tab ->
                            val label = if (tab == DownloadTopTab.ACTIVE && state.activeTasks.isNotEmpty()) {
                                "${tab.label} (${state.activeTasks.size})"
                            } else {
                                tab.label
                            }
                            SegmentedButton(
                                selected = state.activeTab == tab,
                                onClick = { onAction(DownloadUiAction.SelectTab(tab)) },
                                shape = SegmentedButtonDefaults.itemShape(index, DownloadTopTab.entries.size),
                                label = { Text(label) },
                            )
                        }
                    }

                    if (state.activeTab == DownloadTopTab.DOWNLOADED) {
                        OutlinedTextField(
                            value = state.localQuery,
                            onValueChange = { onAction(DownloadUiAction.QueryChanged(it)) },
                            placeholder = { Text("离线检索本地已下载内容") },
                            singleLine = true,
                            leadingIcon = { Icon(MrdsIcons.Search, contentDescription = null) },
                            trailingIcon = {
                                if (state.localQuery.isNotEmpty()) {
                                    IconButton(onClick = { onAction(DownloadUiAction.QueryChanged("")) }) {
                                        Icon(MrdsIcons.Close, contentDescription = "清除")
                                    }
                                }
                            },
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DownloadedMediaFilter.entries.forEach { filter ->
                                FilterChip(
                                    selected = state.mediaFilter == filter,
                                    onClick = { onAction(DownloadUiAction.SelectFilter(filter)) },
                                    label = { Text(filter.label) },
                                )
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        val scrollKey = if (state.activeTab == DownloadTopTab.ACTIVE) "active" else state.mediaFilter.name
        scrollStates.SaveableStateProvider(scrollKey) {
            when (state.activeTab) {
                DownloadTopTab.DOWNLOADED -> DownloadedContentList(
                    state = state,
                    onAction = onAction,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                )
                DownloadTopTab.ACTIVE -> ActiveDownloadsList(
                    tasks = state.activeTasks,
                    onAction = onAction,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                )
            }
        }
    }
}

@Composable
private fun DownloadedContentList(
    state: DownloadUiState,
    onAction: (DownloadUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state.mediaFilter) {
        DownloadedMediaFilter.POST -> {
            if (state.archives.isEmpty()) {
                MrdsEmptyState(
                    title = "暂无整帖离线归档",
                    subtitle = "在帖子详情点击「下载」即可完整保存图文与视频供离线查看",
                    icon = MrdsIcons.Download,
                    modifier = modifier,
                )
            } else {
                LazyColumn(
                    modifier = modifier,
                    contentPadding = PaddingValues(vertical = 8.dp),
                ) {
                    items(state.archives, key = { it.postId }) { archive ->
                        ArchivePostRow(
                            archive = archive,
                            onClick = { onAction(DownloadUiAction.OpenPost(archive.postId, archive.title)) },
                            onDelete = { onAction(DownloadUiAction.DeleteArchive(archive.postId)) },
                        )
                    }
                }
            }
        }
        DownloadedMediaFilter.VIDEO -> {
            if (state.videos.isEmpty()) {
                MrdsEmptyState(
                    title = "暂无已下载视频",
                    subtitle = "整帖归档里的视频也会自动汇聚到这里",
                    icon = MrdsIcons.VideoLibrary,
                    modifier = modifier,
                )
            } else {
                LazyColumn(
                    modifier = modifier,
                    contentPadding = PaddingValues(vertical = 8.dp),
                ) {
                    items(state.videos, key = { "${it.postId}:${it.mediaId}" }) { item ->
                        MediaAssetRow(
                            item = item,
                            onClick = {
                                onAction(DownloadUiAction.OpenMedia(item.postId, item.mediaId, item.kind != ArchiveAssetKind.IMAGE))
                            },
                            onDelete = { onAction(DownloadUiAction.DeleteMediaAsset(item.postId, item.mediaId)) },
                        )
                    }
                }
            }
        }
        DownloadedMediaFilter.IMAGE -> {
            if (state.images.isEmpty()) {
                MrdsEmptyState(
                    title = "暂无已下载图片",
                    subtitle = "整帖归档里的图片也会自动汇聚到这里",
                    icon = MrdsIcons.Image,
                    modifier = modifier,
                )
            } else {
                LazyColumn(
                    modifier = modifier,
                    contentPadding = PaddingValues(vertical = 8.dp),
                ) {
                    items(state.images, key = { "${it.postId}:${it.mediaId}" }) { item ->
                        MediaAssetRow(
                            item = item,
                            onClick = {
                                onAction(DownloadUiAction.OpenMedia(item.postId, item.mediaId, item.kind != ArchiveAssetKind.IMAGE))
                            },
                            onDelete = { onAction(DownloadUiAction.DeleteMediaAsset(item.postId, item.mediaId)) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ArchivePostRow(
    archive: OfflineArchive,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = archive.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${formatBytes(archive.totalBytes)} · ${archive.imageCount} 图 ${archive.videoCount} 视频",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(MrdsIcons.DeleteOutline, contentDescription = "删除")
            }
        }
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            thickness = 0.5.dp,
            color = MrdsThemeExtras.semantic.hairlineDivider,
        )
    }
}

@Composable
private fun MediaAssetRow(
    item: DownloadedMediaItem,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (item.kind == ArchiveAssetKind.IMAGE) MrdsIcons.Image else MrdsIcons.VideoLibrary,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = item.postTitle,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${formatBytes(item.bytes)}${if (item.belongsToFullPost) " · 来自整帖归档" else ""}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(MrdsIcons.DeleteOutline, contentDescription = "删除")
            }
        }
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            thickness = 0.5.dp,
            color = MrdsThemeExtras.semantic.hairlineDivider,
        )
    }
}

@Composable
private fun ActiveDownloadsList(
    tasks: List<DownloadTask>,
    onAction: (DownloadUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (tasks.isEmpty()) {
        MrdsEmptyState(
            title = "没有进行中的下载任务",
            icon = MrdsIcons.CheckCircle,
            modifier = modifier,
        )
        return
    }
    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = { onAction(DownloadUiAction.PauseAll) }) {
                Text("全部暂停")
            }
            TextButton(onClick = { onAction(DownloadUiAction.ResumeAll) }) {
                Text("全部继续")
            }
        }
        LazyColumn(modifier = Modifier.weight(1f)) {
            items(tasks, key = { it.taskId }) { task ->
                val progress = task.totalBytes?.takeIf { it > 0L }?.let { total ->
                    (task.bytesDownloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = task.title,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = task.statusSummary(),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        when (task.state) {
                            DownloadState.RUNNING, DownloadState.QUEUED -> {
                                IconButton(onClick = { onAction(DownloadUiAction.PauseTask(task.taskId)) }) {
                                    Icon(MrdsIcons.Pause, contentDescription = "暂停")
                                }
                            }
                            DownloadState.PAUSED -> {
                                IconButton(onClick = { onAction(DownloadUiAction.ResumeTask(task.taskId)) }) {
                                    Icon(MrdsIcons.PlayArrow, contentDescription = "继续")
                                }
                            }
                            DownloadState.FAILED -> {
                                IconButton(onClick = { onAction(DownloadUiAction.RetryTask(task.taskId)) }) {
                                    Icon(MrdsIcons.Refresh, contentDescription = "重试")
                                }
                            }
                            DownloadState.CANCELLED, DownloadState.COMPLETED -> Unit
                        }
                        IconButton(onClick = { onAction(DownloadUiAction.RemoveTask(task.taskId)) }) {
                            Icon(MrdsIcons.Close, contentDescription = "移除")
                        }
                    }
                    if (progress != null) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else if (task.state == DownloadState.RUNNING) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = MrdsThemeExtras.semantic.hairlineDivider,
                )
            }
        }
    }
}

private fun DownloadTask.statusSummary(): String {
    val stateLabel = when (state) {
        DownloadState.QUEUED -> "等待中"
        DownloadState.RUNNING -> "下载中"
        DownloadState.PAUSED -> "已暂停"
        DownloadState.COMPLETED -> "已完成"
        DownloadState.FAILED -> failureReason ?: "下载失败"
        DownloadState.CANCELLED -> "已取消"
    }
    val sizeLabel = if (totalBytes != null && totalBytes > 0L) {
        "${formatBytes(bytesDownloaded)} / ${formatBytes(totalBytes)}"
    } else {
        formatBytes(bytesDownloaded)
    }
    return "$stateLabel · $sizeLabel"
}
