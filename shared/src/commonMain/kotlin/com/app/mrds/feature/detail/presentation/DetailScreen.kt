package com.app.mrds.feature.detail.presentation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.PostBlock
import com.app.mrds.core.model.PostDetail
import com.app.mrds.core.ui.adaptive.PaneBackHandler
import com.app.mrds.core.ui.adaptive.WindowLayout
import com.app.mrds.core.ui.component.ErrorState
import com.app.mrds.core.ui.component.PostListSkeleton
import com.app.mrds.core.ui.component.VerticalScrollbar
import com.app.mrds.core.ui.component.media.GalleryImage
import com.app.mrds.core.ui.component.media.MediaGalleryViewer
import com.app.mrds.core.ui.component.media.VideoPlayerFullscreenDialog
import com.app.mrds.core.ui.component.media.formatDurationMs
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons
import com.app.mrds.core.ui.theme.ThemeExtras
import com.app.mrds.core.ui.theme.tintColorSchemeForCover
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.openani.mediamp.compose.rememberMediampPlayer

/** 宽屏评论侧栏宽度（MRDS Complete：右讨论 438dp）。 */
private val DetailCommentsSideWidth = 438.dp

/** 评论侧栏打开时至少还要留给正文的可读宽度。 */
private val DetailCommentsMinArticleWidth = 360.dp

/** 专注阅读正文栏：.focus .copy max-width 696。 */
private val DetailFocusCopyWidth = 696.dp

/** 专注阅读图片相对正文栏两侧的出血量：.wide .focus .copy figure ±108。 */
private val DetailFocusFigureBleed = 108.dp

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DetailScreen(
    listState: LazyListState,
    state: DetailUiState,
    windowLayout: WindowLayout,
    imageLoader: ArticleImageLoader,
    snackbarHostState: SnackbarHostState,
    selectVideoUrl: (PostBlock.Video) -> String,
    onAction: (DetailUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    PaneBackHandler(
        enabled = state.isImmersiveFullscreen && !state.commentsOpen &&
            !state.videoFullscreen && state.lightboxImageUrl == null,
    ) {
        onAction(DetailUiAction.ToggleFullscreen)
    }
    val baseScheme = MaterialTheme.colorScheme
    val isDark = baseScheme.background.luminance() < 0.5f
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
        val blocks = state.detail?.blocks.orEmpty()
        val activeVideoSession = state.activeVideo
        val videoPlayer = if (activeVideoSession != null) rememberMediampPlayer() else null
        if (videoPlayer != null) {
            DetailVideoPlaybackHost(state = state, player = videoPlayer, onAction = onAction)
        }
        // Track block and in-block offset so the reading anchor restores the saved position.
        LaunchedEffect(state.postId, blocks.size) {
            if (blocks.isEmpty()) return@LaunchedEffect
            snapshotFlow {
                val itemSize = listState.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 0
                val fraction = if (itemSize > 0) {
                    listState.firstVisibleItemScrollOffset.toFloat() / itemSize
                } else {
                    0f
                }
                listState.firstVisibleItemIndex to fraction.coerceIn(0f, 1f)
            }
                .distinctUntilChanged()
                .debounce(600)
                .collect { (visibleIdx, fraction) ->
                    val blockIdx = visibleIdx - 1
                    val block = blocks.getOrNull(blockIdx) ?: return@collect
                    onAction(DetailUiAction.SaveReadingAnchor(block.blockId, fraction))
                }
        }

        Scaffold(
            modifier = modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState, Modifier.padding(bottom = ReaderToolbarClearance)) },
        ) { innerPadding ->
            BoxWithConstraints(Modifier.fillMaxSize().padding(innerPadding)) {
                val compact = windowLayout.isCompactWidth
                val focus = state.isImmersiveFullscreen
                val available = maxWidth

                // 评论：优先右栏 438dp（无分栏 / 已退出分栏的宽屏）；放不下时退到底部面板。
                val sideComments = state.commentsOpen && !compact &&
                    available >= DetailCommentsSideWidth + DetailCommentsMinArticleWidth
                // 打开讨论栏后正文窗格只剩剩余宽度，行宽与留白必须按它重算，否则会被居中压窄。
                val articleWidth = if (sideComments) available - DetailCommentsSideWidth - 1.dp else available

                // 正文栏与图片出血：按 style.css 的 .reader/.focus 数值换算。
                val maxColumn = state.maxLineWidthDp.dp.coerceIn(480.dp, 744.dp)
                val textSide: Dp = when {
                    focus && compact -> 21.dp
                    focus -> ((articleWidth - DetailFocusCopyWidth) / 2).coerceAtLeast(20.dp)
                    compact -> 20.dp
                    else -> maxOf(38.dp, (articleWidth - maxColumn) / 2)
                }
                val imageSide: Dp = when {
                    compact -> 0.dp
                    focus -> (textSide - DetailFocusFigureBleed).coerceAtLeast(0.dp)
                    else -> textSide
                }

                // 分栏时详情窗格只有所剩宽度。打开评论要收起左侧列表，否则会挤成三栏：
                // DetailRoute 通过 onCommentsOpenChanged 通知 AppNavigation 收起分栏（导航轨仍保留）。
                val inSplitPane = windowLayout.supportsTwoPaneDetail &&
                    available < windowLayout.contentWidthDp.dp - 16.dp
                val pendingSplitCollapse = inSplitPane && state.commentsOpen
                val showBottomSheet = state.commentsOpen && !sideComments && !pendingSplitCollapse

                Row(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        when {
                            state.isLoading && state.detail == null -> PostListSkeleton()
                            state.blockingErrorMessage != null && state.detail == null -> {
                                ErrorState(
                                    message = state.blockingErrorMessage,
                                    onRetry = { onAction(DetailUiAction.Reload) },
                                )
                            }
                            state.detail != null -> {
                                DetailArticlePane(
                                    state = state,
                                    listState = listState,
                                    detail = state.detail,
                                    blocks = blocks,
                                    compact = compact,
                                    focus = focus,
                                    textSide = textSide,
                                    imageSide = imageSide,
                                    videoPlayer = videoPlayer,
                                    imageLoader = imageLoader,
                                    selectVideoUrl = selectVideoUrl,
                                    onAction = onAction,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                    if (sideComments) {
                        VerticalDivider(color = ThemeExtras.semantic.hairlineDivider)
                        CommentsPane(
                            listState = commentState,
                            comments = state.comments,
                            isLoading = state.isCommentsLoading,
                            postAuthor = state.detail?.author,
                            isCompact = false,
                            onClose = { onAction(DetailUiAction.CloseComments) },
                            modifier = Modifier.width(DetailCommentsSideWidth).fillMaxHeight(),
                        )
                    }
                }

                if (showBottomSheet) {
                    ModalBottomSheet(
                        onDismissRequest = { onAction(DetailUiAction.CloseComments) },
                        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                        containerColor = MaterialTheme.colorScheme.background,
                        dragHandle = { DetailCommentsDragHandle() },
                    ) {
                        CommentsPane(
                            listState = commentState,
                            comments = state.comments,
                            isLoading = state.isCommentsLoading,
                            postAuthor = state.detail?.author,
                            isCompact = true,
                            onClose = { onAction(DetailUiAction.CloseComments) },
                            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.74f),
                        )
                    }
                }
            }
        }

        val lightboxUrl = state.lightboxImageUrl
        if (lightboxUrl != null) {
            val images = blocks.filterIsInstance<PostBlock.Image>()
            val lightboxIndex = images.indexOfFirst { it.url == lightboxUrl }
            val galleryImages = images.map { image ->
                val alt = image.alt.ifBlank { null }
                state.localImagePaths[image.mediaId]?.let { GalleryImage.Local(it, alt) }
                    ?: GalleryImage.Remote(image.url, alt)
            }
            Dialog(
                onDismissRequest = { onAction(DetailUiAction.DismissLightbox) },
                properties = DialogProperties(usePlatformDefaultWidth = false),
            ) {
                MediaGalleryViewer(
                    images = galleryImages,
                    initialIndex = lightboxIndex,
                    imageLoader = imageLoader,
                    onClose = { onAction(DetailUiAction.DismissLightbox) },
                    onDownload = { index ->
                        images.getOrNull(index)?.let { onAction(DetailUiAction.DownloadImage(it.mediaId)) }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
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
        if (activeVideo != null && state.videoFullscreen && videoPlayer != null) {
            VideoPlayerFullscreenDialog(
                player = videoPlayer,
                title = state.detail?.title ?: state.initialTitle,
                downloadTask = state.postTasks.videoDownloadTask(activeVideo.mediaId),
                onExitFullscreen = { onAction(DetailUiAction.ToggleVideoFullscreen) },
                onDownload = { onAction(DetailUiAction.DownloadVideo(activeVideo.mediaId)) },
                onRetry = { onAction(DetailUiAction.RetryVideo) },
                onClose = { onAction(DetailUiAction.CloseVideoPlayer) },
                onSaveCheckpoint = { pos, playing ->
                    onAction(DetailUiAction.SaveVideoCheckpoint(activeVideo.mediaId, pos, playing))
                },
            )
        }
    }
}

/**
 * 正文窗格：readbar → 滚动正文（heading、blocks、查看评论）→ 底部渐变 → 悬浮工具栏。
 * 专注阅读使用 .focus 排版：#fffefa 纸面、居中 39sp 标题、956 纸宽 / 696 正文、顶部进度线。
 */
@Composable
private fun DetailArticlePane(
    state: DetailUiState,
    listState: LazyListState,
    detail: PostDetail,
    blocks: List<PostBlock>,
    compact: Boolean,
    focus: Boolean,
    textSide: Dp,
    imageSide: Dp,
    videoPlayer: org.openani.mediamp.MediampPlayer?,
    imageLoader: ArticleImageLoader,
    selectVideoUrl: (PostBlock.Video) -> String,
    onAction: (DetailUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val firstImageBlockId = remember(blocks) {
        blocks.firstOrNull { it is PostBlock.Image }?.blockId
    }

    // 滚动状态：deep = scrollTop > 80；scrolling 时隐藏工具条/底部渐变；nearfilm 时也隐藏。
    val density = LocalDensity.current
    val headerThreshold = with(density) { 80.dp.roundToPx() }
    val hideThreshold = with(density) { 48.dp.roundToPx() }
    var deep by remember(state.postId, headerThreshold) {
        mutableStateOf(listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > headerThreshold)
    }
    var scrollHidden by remember(state.postId) { mutableStateOf(false) }
    LaunchedEffect(listState, headerThreshold, hideThreshold) {
        var previousIndex = listState.firstVisibleItemIndex
        var previousOffset = listState.firstVisibleItemScrollOffset
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (index, offset) ->
                if (index != previousIndex || offset != previousOffset) {
                    val downward = index > previousIndex || (index == previousIndex && offset > previousOffset)
                    deep = index > 0 || offset > headerThreshold
                    if (downward && (index > 0 || offset > hideThreshold)) {
                        scrollHidden = true
                    } else if (!downward) {
                        scrollHidden = false
                    }
                    previousIndex = index
                    previousOffset = offset
                }
            }
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collectLatest { scrolling ->
            if (!scrolling) {
                delay(150)
                scrollHidden = false
            }
        }
    }

    val videoKeys = remember(blocks) {
        blocks.filterIsInstance<PostBlock.Video>().map { it.blockId }.toSet()
    }
    val nearFilm by remember(listState, videoKeys, density) {
        derivedStateOf {
            val info = listState.layoutInfo
            val viewport = info.viewportSize.height
            if (viewport <= 0 || videoKeys.isEmpty()) {
                false
            } else {
                val bandTop = viewport - with(density) { 110.dp.toPx() }
                val bandBottom = viewport - with(density) { 98.dp.toPx() }
                info.visibleItemsInfo.any { item ->
                    item.key in videoKeys && item.offset < bandBottom && item.offset + item.size > bandTop
                }
            }
        }
    }

    val toolbarVisible = !focus && !scrollHidden && !nearFilm
    val maskVisible = toolbarVisible

    // .focus .paper max-width 956 —— 标题区比 696 的 copy 栏更宽（956 / 696 差 130 两侧）。
    val headingSide: Dp = if (focus && !compact) (textSide - 130.dp).coerceAtLeast(20.dp) else textSide

    val anchorIndex = remember(state.readingAnchor, blocks) {
        val id = state.readingAnchor?.blockId ?: return@remember -1
        blocks.indexOfFirst { it.blockId == id }
    }

    Column(modifier) {
        if (!focus && !state.anchorBannerDismissed && anchorIndex > 0) {
            // 阅读位置恢复提示（保留已有行为）：只在非专注阅读的顶部显示。
            DetailAnchorBanner(
                onRestore = {
                    val fraction = state.readingAnchor?.offsetFraction ?: 0f
                    scope.launch {
                        listState.animateScrollToItem(anchorIndex + 1)
                        if (fraction > 0f) {
                            val blockSize = listState.layoutInfo.visibleItemsInfo
                                .firstOrNull { it.index == anchorIndex + 1 }?.size ?: 0
                            if (blockSize > 0) {
                                listState.animateScrollToItem(anchorIndex + 1, (blockSize * fraction).toInt())
                            }
                        }
                    }
                    onAction(DetailUiAction.DismissAnchorBanner)
                },
                onDismiss = { onAction(DetailUiAction.DismissAnchorBanner) },
            )
        }
        if (!focus) {
            DetailReadBar(
                state = state,
                isCompact = compact,
                isFocus = false,
                deep = deep,
                showCommentAction = !state.commentsOpen && !toolbarVisible,
                onAction = onAction,
                contentPadding = if (compact) {
                    PaddingValues(start = 20.dp, end = 8.dp)
                } else {
                    PaddingValues(horizontal = textSide)
                },
            )
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            val topStart: Dp = when {
                focus && compact -> 76.dp
                focus -> 52.dp
                compact -> 15.dp
                else -> 14.dp
            }
            val bottomPad: Dp = if (focus) 48.dp else ReaderToolbarClearance + 17.dp

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = topStart, bottom = bottomPad),
            ) {
                item(key = "__header__", contentType = "header") {
                    Box(Modifier.fillMaxWidth().padding(horizontal = headingSide)) {
                        DetailHeader(
                            detail = detail,
                            onCategory = { slug, name -> onAction(DetailUiAction.OpenCategory(slug, name)) },
                            onTag = { slug, label -> onAction(DetailUiAction.OpenTag(slug, label)) },
                            isFocus = focus,
                            isCompact = compact,
                        )
                    }
                }
                itemsIndexed(
                    items = blocks,
                    key = { _, block -> block.blockId },
                    contentType = { _, block -> block::class },
                ) { index, block ->
                    val previous = blocks.getOrNull(index - 1)
                    val topGap = detailBlockTopGap(
                        previous = previous,
                        block = block,
                        isFirstBlock = index == 0,
                        isCompact = compact,
                        isFocus = focus,
                    )
                    val side = if (block is PostBlock.Image || block is PostBlock.Video) imageSide else textSide
                    Box(Modifier.fillMaxWidth().padding(horizontal = side).padding(top = topGap)) {
                        DetailBlockContent(
                            block = block,
                            bodyTextSizeSp = state.bodyTextSizeSp,
                            isCompact = compact,
                            isFocus = focus,
                            isHeroImage = block.blockId == firstImageBlockId,
                            imageLoader = imageLoader,
                            localImagePath = (block as? PostBlock.Image)?.let { state.localImagePaths[it.mediaId] },
                            onOpenImage = { onAction(DetailUiAction.OpenImage(it)) },
                            videoContent = { video ->
                                DetailVideoBlock(
                                    block = video,
                                    imageLoader = imageLoader,
                                    posterUrl = state.initialCoverUrl?.takeIf {
                                        it.isNotBlank() && videoKeys.firstOrNull() == video.blockId &&
                                            state.offlineAssets.isEmpty()
                                    },
                                    state = state,
                                    player = videoPlayer,
                                    selectVideoUrl = selectVideoUrl,
                                    onAction = onAction,
                                    isCompact = compact,
                                )
                            },
                        )
                    }
                }
                item(key = "__comments_link__", contentType = "footer") {
                    DetailCommentsLink(
                        onClick = { onAction(DetailUiAction.ToggleComments) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = textSide)
                            .padding(top = 33.dp),
                    )
                }
            }

            if (!focus) {
                val maskAlpha by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = if (maskVisible) 1f else 0f,
                    label = "detailBottomMask",
                )
                if (maskAlpha > 0f) {
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(if (compact) 99.dp else 104.dp)
                            .alpha(maskAlpha)
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    0.85f to MaterialTheme.colorScheme.background,
                                    1f to MaterialTheme.colorScheme.background,
                                ),
                            ),
                    )
                }
            }

            if (!focus) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = toolbarVisible,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut(),
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    FloatingReaderToolbar(
                        state = state,
                        isCompact = compact,
                        onAction = onAction,
                    )
                }
            }

            if (focus) {
                DetailFocusProgress(listState = listState, modifier = Modifier.align(Alignment.TopStart))
                DetailReadBar(
                    state = state,
                    isCompact = compact,
                    isFocus = true,
                    deep = false,
                    showCommentAction = false,
                    onAction = onAction,
                    contentPadding = if (compact) {
                        PaddingValues(horizontal = 8.dp)
                    } else {
                        PaddingValues(start = 20.dp, end = 30.dp)
                    },
                    modifier = Modifier.align(Alignment.TopStart).padding(top = 3.dp),
                )
            }

            if (!focus && !compact) {
                VerticalScrollbar(
                    listState = listState,
                    modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun DetailAnchorBanner(
    onRestore: () -> Unit,
    onDismiss: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "检测到上次阅读位置",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Row {
                TextButton(onClick = onRestore) { Text("恢复位置") }
                IconButton(onClick = onDismiss) {
                    AppIcon(AppIcons.Close, contentDescription = "关闭", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

/** 正文末尾的「查看评论 →」入口（原型 .end，不是假数据，只是打开已有评论）。 */
@Composable
private fun DetailCommentsLink(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        HorizontalDivider(thickness = 0.5.dp, color = ThemeExtras.semantic.hairlineDivider)
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("查看评论", color = MaterialTheme.colorScheme.primary, fontSize = 15.sp)
            AppIcon(AppIcons.ArrowForward, null, Modifier.size(18.dp), MaterialTheme.colorScheme.primary)
        }
    }
}

/** 专注阅读顶部 3dp 进度线（.focus .progress）。 */
@Composable
private fun DetailFocusProgress(
    listState: LazyListState,
    modifier: Modifier = Modifier,
) {
    val progress by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            if (total <= 1) {
                0.02f
            } else {
                val size = info.visibleItemsInfo.firstOrNull()?.size?.coerceAtLeast(1) ?: 1
                val value = (listState.firstVisibleItemIndex + listState.firstVisibleItemScrollOffset.toFloat() / size) / total
                value.coerceIn(0.02f, 1f)
            }
        }
    }
    Box(
        modifier
            .fillMaxWidth()
            .height(3.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Box(
            Modifier
                .fillMaxWidth(progress)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}

@Composable
private fun DetailCommentsDragHandle() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(width = 34.dp, height = 4.dp)
                .background(
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    RoundedCornerShape(3.dp),
                ),
        )
    }
}
