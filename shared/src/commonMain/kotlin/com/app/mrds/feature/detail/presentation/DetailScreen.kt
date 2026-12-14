package com.app.mrds.feature.detail.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.CommentList
import com.app.mrds.core.model.PostBlock
import com.app.mrds.core.model.PostComment
import com.app.mrds.core.ui.adaptive.MrdsWindowLayout
import com.app.mrds.core.ui.component.ArticleZoomImage
import com.app.mrds.core.ui.component.MrdsEmptyState
import com.app.mrds.core.ui.component.MrdsErrorState
import com.app.mrds.core.ui.component.PostListSkeleton
import com.app.mrds.core.ui.icon.MrdsIcons
import com.app.mrds.core.ui.theme.MrdsThemeExtras
import com.app.mrds.core.ui.theme.tintColorSchemeForCover
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.openani.mediamp.compose.MediampPlayerSurface
import org.openani.mediamp.compose.rememberMediampPlayer
import org.openani.mediamp.playUri

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun DetailScreen(
    listState: LazyListState,
    state: DetailUiState,
    windowLayout: MrdsWindowLayout,
    imageLoader: ArticleImageLoader,
    snackbarHostState: SnackbarHostState,
    selectVideoUrl: (PostBlock.Video) -> String,
    onAction: (DetailUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val baseScheme = MaterialTheme.colorScheme
    val isDark = isSystemInDarkTheme()
    val coverTintSeed = state.initialCoverUrl
        ?: state.detail?.blocks?.filterIsInstance<PostBlock.Image>()?.firstOrNull()?.url
        ?: state.postId
    val detailScheme = remember(baseScheme, coverTintSeed, isDark, state.detailCoverDynamicColor) {
        tintColorSchemeForCover(
            base = baseScheme,
            seedKey = coverTintSeed,
            isDark = isDark,
            enabled = state.detailCoverDynamicColor,
        )
    }

    MaterialTheme(colorScheme = detailScheme) {
        val commentState = rememberLazyListState()
        val scope = rememberCoroutineScope()
        val blocks = state.detail?.blocks.orEmpty()

        // Track reading scroll position cleanly (anchor restores scroll block index only).
        LaunchedEffect(state.postId, blocks.size) {
            if (blocks.isEmpty()) return@LaunchedEffect
            snapshotFlow { listState.firstVisibleItemIndex }
                .distinctUntilChanged()
                .debounce(600)
                .collect { visibleIdx ->
                    val blockIdx = visibleIdx - 1
                    val block = blocks.getOrNull(blockIdx) ?: return@collect
                    onAction(DetailUiAction.SaveReadingAnchor(block.blockId, 0f))
                }
        }

        Scaffold(
            modifier = modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { onAction(DetailUiAction.NavigateBack) }) {
                            Icon(MrdsIcons.ArrowBack, contentDescription = "返回")
                        }
                    },
                    title = {
                        Text(
                            text = state.detail?.title ?: state.initialTitle,
                            maxLines = 1,
                        )
                    },
                    actions = {
                        if (windowLayout.supportsTwoPaneDetail) {
                            IconButton(onClick = { onAction(DetailUiAction.ToggleFullscreen) }) {
                                Icon(
                                    imageVector = if (state.isImmersiveFullscreen) {
                                        MrdsIcons.CloseFullscreen
                                    } else {
                                        MrdsIcons.OpenInFull
                                    },
                                    contentDescription = if (state.isImmersiveFullscreen) "退出全屏阅读" else "全屏沉浸阅读",
                                )
                            }
                        }
                    },
                )
            },
            bottomBar = {
                if (!windowLayout.supportsTwoPaneDetail) {
                    BottomExpressiveActionBar(
                        state = state,
                        onAction = onAction,
                    )
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
                    when {
                        state.isLoading && state.detail == null -> PostListSkeleton()
                        state.blockingErrorMessage != null && state.detail == null -> {
                            MrdsErrorState(
                                message = state.blockingErrorMessage,
                                onRetry = { onAction(DetailUiAction.Reload) },
                            )
                        }
                        state.detail != null -> {
                            val anchorIndex = remember(state.readingAnchor, blocks) {
                                val id = state.readingAnchor?.blockId ?: return@remember -1
                                blocks.indexOfFirst { it.blockId == id }
                            }
                            Column(modifier = Modifier.fillMaxSize()) {
                                if (!state.anchorBannerDismissed && anchorIndex > 0) {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = "检测到上次阅读位置",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            )
                                            Row {
                                                TextButton(
                                                    onClick = {
                                                        scope.launch {
                                                            listState.animateScrollToItem(anchorIndex + 1)
                                                        }
                                                        onAction(DetailUiAction.DismissAnchorBanner)
                                                    },
                                                ) {
                                                    Text("恢复位置")
                                                }
                                                IconButton(onClick = { onAction(DetailUiAction.DismissAnchorBanner) }) {
                                                    Icon(MrdsIcons.Close, contentDescription = "关闭", modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }
                                    }
                                }

                                Box(
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    contentAlignment = Alignment.TopCenter,
                                ) {
                                    LazyColumn(
                                        state = listState,
                                        modifier = Modifier
                                            .widthIn(max = state.maxLineWidthDp.dp)
                                            .fillMaxSize(),
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                                        verticalArrangement = Arrangement.spacedBy(14.dp),
                                    ) {
                                        item(key = "__header__") {
                                            val detail = state.detail
                                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                                Text(
                                                    text = detail.title,
                                                    style = MaterialTheme.typography.headlineSmall,
                                                )
                                                val meta = listOfNotNull(
                                                    detail.author?.takeIf { it.isNotBlank() },
                                                    detail.publishedLabel?.takeIf { it.isNotBlank() },
                                                ).joinToString(" · ")
                                                if (meta.isNotEmpty()) {
                                                    Text(
                                                        text = meta,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                                if (detail.categories.isNotEmpty() || detail.tags.isNotEmpty()) {
                                                    FlowRow(
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                                    ) {
                                                        detail.categories.forEach { cat ->
                                                            AssistChip(
                                                                onClick = { onAction(DetailUiAction.OpenCategory(cat.slug, cat.name)) },
                                                                label = { Text(cat.name) },
                                                            )
                                                        }
                                                        detail.tags.forEach { tag ->
                                                            AssistChip(
                                                                onClick = { onAction(DetailUiAction.OpenTag(tag.url, tag.text)) },
                                                                label = { Text("#${tag.text}") },
                                                            )
                                                        }
                                                    }
                                                }
                                                HorizontalDivider(
                                                    thickness = 0.5.dp,
                                                    color = MrdsThemeExtras.semantic.hairlineDivider,
                                                )
                                            }
                                        }

                                        items(blocks, key = { it.blockId }) { block ->
                                            when (block) {
                                                is PostBlock.Text -> Text(
                                                    text = block.value,
                                                    style = MaterialTheme.typography.bodyLarge.copy(
                                                        fontSize = state.bodyTextSizeSp.sp,
                                                        lineHeight = (state.bodyTextSizeSp * 1.6f).sp,
                                                    ),
                                                )
                                                is PostBlock.Hyperlink -> Text(
                                                    text = block.label.ifBlank { block.url },
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.primary,
                                                )
                                                is PostBlock.Image -> {
                                                    val req = remember(imageLoader, block.url) {
                                                        imageLoader.request(block.url, previewSize = 1280)
                                                    }
                                                    AsyncImage(
                                                        model = req,
                                                        imageLoader = imageLoader.coil,
                                                        contentDescription = block.alt.ifBlank { null },
                                                        contentScale = ContentScale.FillWidth,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clip(RoundedCornerShape(12.dp))
                                                            .heightIn(min = 120.dp)
                                                            .clickable { onAction(DetailUiAction.OpenImage(block.url)) },
                                                    )
                                                }
                                                is PostBlock.Video -> {
                                                    val url = selectVideoUrl(block)
                                                    VideoPlayCard(
                                                        onClick = { onAction(DetailUiAction.ClickVideo(block.mediaId, url)) },
                                                    )
                                                }
                                                is PostBlock.Missing -> Unit
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (windowLayout.supportsTwoPaneDetail) {
                    WideRightRailToolbar(
                        state = state,
                        onAction = onAction,
                    )
                    if (state.commentsOpen) {
                        HorizontalDivider(
                            modifier = Modifier.fillMaxHeight().width(0.5.dp),
                            color = MrdsThemeExtras.semantic.hairlineDivider,
                        )
                        CommentsPane(
                            listState = commentState,
                            comments = state.comments,
                            isLoading = state.isCommentsLoading,
                            onClose = { onAction(DetailUiAction.CloseComments) },
                            modifier = Modifier
                                .width(360.dp)
                                .fillMaxHeight(),
                        )
                    }
                }
            }
        }

        if (!windowLayout.supportsTwoPaneDetail && state.commentsOpen) {
            ModalBottomSheet(onDismissRequest = { onAction(DetailUiAction.CloseComments) }) {
                CommentsPane(
                    listState = commentState,
                    comments = state.comments,
                    isLoading = state.isCommentsLoading,
                    onClose = { onAction(DetailUiAction.CloseComments) },
                    modifier = Modifier.fillMaxWidth().height(480.dp),
                )
            }
        }

        val lightboxUrl = state.lightboxImageUrl
        if (lightboxUrl != null) {
            Dialog(
                onDismissRequest = { onAction(DetailUiAction.DismissLightbox) },
                properties = DialogProperties(usePlatformDefaultWidth = false),
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        ArticleZoomImage(
                            address = lightboxUrl,
                            loader = imageLoader,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                        )
                        IconButton(
                            onClick = { onAction(DetailUiAction.DismissLightbox) },
                            modifier = Modifier.align(Alignment.TopEnd).padding(16.dp),
                        ) {
                            Icon(MrdsIcons.Close, contentDescription = "关闭图片")
                        }
                    }
                }
            }
        }

        val prompt = state.resumePrompt
        if (prompt != null) {
            AlertDialog(
                onDismissRequest = { onAction(DetailUiAction.DismissResumePrompt) },
                title = { Text("继续上次播放进度？") },
                text = { Text("检测到上次播放到 ${formatDurationMs(prompt.savedPositionMs)}") },
                confirmButton = {
                    Button(onClick = { onAction(DetailUiAction.ConfirmResumeVideo) }) {
                        Text("继续播放")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { onAction(DetailUiAction.RestartVideoFromPrompt) }) {
                        Text("从头播放")
                    }
                },
            )
        }

        val activeVideo = state.activeVideo
        if (activeVideo != null) {
            VideoPlayerModal(
                session = activeVideo,
                onSaveCheckpoint = { pos, playing ->
                    onAction(DetailUiAction.SaveVideoCheckpoint(activeVideo.mediaId, pos, playing))
                },
                onRestart = { onAction(DetailUiAction.RestartActiveVideo) },
                onClose = { onAction(DetailUiAction.CloseVideoPlayer) },
            )
        }
    }
}

@Composable
private fun VideoPlayCard(
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = MrdsIcons.PlayArrow,
                        contentDescription = "播放视频",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        text = "全屏播放",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BottomExpressiveActionBar(
    state: DetailUiState,
    onAction: (DetailUiAction) -> Unit,
) {
    var downloadMenuExpanded by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ButtonGroup(
                overflowIndicator = {},
                modifier = Modifier.weight(1f),
            ) {
                toggleableItem(
                    checked = state.isFavorite,
                    label = "收藏",
                    onCheckedChange = { onAction(DetailUiAction.ToggleFavorite) },
                )
                toggleableItem(
                    checked = state.isWatchLater,
                    label = "稍后看",
                    onCheckedChange = { onAction(DetailUiAction.ToggleWatchLater) },
                )
                clickableItem(
                    onClick = { onAction(DetailUiAction.ToggleComments) },
                    label = state.comments?.let { "评论(${it.count})" } ?: "评论",
                )
            }

            Box {
                SplitButtonLayout(
                    leadingButton = {
                        SplitButtonDefaults.TonalLeadingButton(
                            onClick = { onAction(DetailUiAction.DownloadFullPost) },
                        ) {
                            Icon(
                                imageVector = MrdsIcons.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("下载")
                        }
                    },
                    trailingButton = {
                        SplitButtonDefaults.TonalTrailingButton(
                            checked = downloadMenuExpanded,
                            onCheckedChange = { downloadMenuExpanded = it },
                        ) {
                            Icon(
                                imageVector = MrdsIcons.KeyboardArrowDown,
                                contentDescription = "更多下载选项",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    },
                )
                DropdownMenu(
                    expanded = downloadMenuExpanded,
                    onDismissRequest = { downloadMenuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("仅下载视频") },
                        onClick = {
                            downloadMenuExpanded = false
                            onAction(DetailUiAction.DownloadVideosOnly)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("仅下载图片") },
                        onClick = {
                            downloadMenuExpanded = false
                            onAction(DetailUiAction.DownloadImagesOnly)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun WideRightRailToolbar(
    state: DetailUiState,
    onAction: (DetailUiAction) -> Unit,
) {
    var downloadMenuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxHeight().width(64.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.fillMaxHeight().padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            IconButton(onClick = { onAction(DetailUiAction.ToggleFavorite) }) {
                Icon(
                    imageVector = if (state.isFavorite) MrdsIcons.Bookmark else MrdsIcons.BookmarkBorder,
                    contentDescription = "收藏",
                    tint = if (state.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { onAction(DetailUiAction.ToggleWatchLater) }) {
                Icon(
                    imageVector = MrdsIcons.Schedule,
                    contentDescription = "稍后看",
                    tint = if (state.isWatchLater) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { onAction(DetailUiAction.ToggleComments) }) {
                Icon(
                    imageVector = MrdsIcons.ChatBubble,
                    contentDescription = "评论",
                    tint = if (state.commentsOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { onAction(DetailUiAction.ToggleFullscreen) }) {
                Icon(
                    imageVector = if (state.isImmersiveFullscreen) MrdsIcons.CloseFullscreen else MrdsIcons.OpenInFull,
                    contentDescription = "全屏沉浸切换",
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Box {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(onClick = { onAction(DetailUiAction.DownloadFullPost) }) {
                        Icon(MrdsIcons.Download, contentDescription = "下载整帖")
                    }
                    IconButton(onClick = { downloadMenuExpanded = true }) {
                        Icon(MrdsIcons.KeyboardArrowDown, contentDescription = "下载视频或图片")
                    }
                }
                DropdownMenu(
                    expanded = downloadMenuExpanded,
                    onDismissRequest = { downloadMenuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("下载整帖") },
                        onClick = {
                            downloadMenuExpanded = false
                            onAction(DetailUiAction.DownloadFullPost)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("仅下载视频") },
                        onClick = {
                            downloadMenuExpanded = false
                            onAction(DetailUiAction.DownloadVideosOnly)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("仅下载图片") },
                        onClick = {
                            downloadMenuExpanded = false
                            onAction(DetailUiAction.DownloadImagesOnly)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun CommentsPane(
    listState: LazyListState,
    comments: CommentList?,
    isLoading: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = comments?.let { "评论 (${it.count})" } ?: "评论",
                style = MaterialTheme.typography.titleMedium,
            )
            IconButton(onClick = onClose) {
                Icon(MrdsIcons.Close, contentDescription = "关闭评论")
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = MrdsThemeExtras.semantic.hairlineDivider)
        when {
            isLoading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            comments == null || comments.items.isEmpty() -> MrdsEmptyState(
                title = "暂无评论",
                icon = MrdsIcons.ChatBubble,
            )
            else -> LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(comments.items, key = { it.id }) { comment ->
                    CommentCard(comment)
                }
            }
        }
    }
}

@Composable
private fun CommentCard(comment: PostComment, depth: Int = 0) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = (depth * 14).dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val header = listOfNotNull(
            comment.author?.takeIf { it.isNotBlank() } ?: "匿名",
            comment.createdLabel?.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
        Text(
            text = header,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = comment.text,
            style = MaterialTheme.typography.bodyMedium,
        )
        if (depth < 2) {
            comment.children.take(3).forEach { child ->
                CommentCard(child, depth + 1)
            }
        }
    }
}

@Composable
private fun VideoPlayerModal(
    session: VideoPlaybackSession,
    onSaveCheckpoint: (positionMs: Long, playing: Boolean) -> Unit,
    onRestart: () -> Unit,
    onClose: () -> Unit,
) {
    val player = rememberMediampPlayer()
    var showRestartHint by remember(session) { mutableStateOf(session.showRestartHint) }

    LaunchedEffect(session.uri, session.startPositionMs) {
        player.playUri(
            uri = session.uri,
            playWhenReady = true,
            startPositionMillis = session.startPositionMs,
        )
    }

    LaunchedEffect(session.showRestartHint, session.startPositionMs) {
        if (session.showRestartHint) {
            showRestartHint = true
            delay(4000)
            showRestartHint = false
        }
    }

    Dialog(
        onDismissRequest = {
            onSaveCheckpoint(player.currentPositionMillis.value, false)
            onClose()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MrdsThemeExtras.semantic.mediaScrim),
            ) {
                MediampPlayerSurface(
                    mediampPlayer = player,
                    modifier = Modifier.fillMaxSize(),
                )
                IconButton(
                    onClick = {
                        onSaveCheckpoint(player.currentPositionMillis.value, false)
                        onClose()
                    },
                    modifier = Modifier.align(Alignment.TopEnd).padding(16.dp),
                ) {
                    Icon(MrdsIcons.Close, contentDescription = "关闭播放器")
                }

                if (showRestartHint) {
                    FilledTonalButton(
                        onClick = {
                            showRestartHint = false
                            player.seekTo(0L)
                            onRestart()
                        },
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(20.dp),
                    ) {
                        Text("从头播放")
                    }
                }
            }
        }
    }
}

private fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    val secStr = if (sec < 10) "0$sec" else "$sec"
    return "$min:$secStr"
}
