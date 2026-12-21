package com.app.mrds.feature.detail.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalToggleButton
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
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
import com.app.mrds.core.ui.adaptive.WindowLayout
import com.app.mrds.core.ui.component.ArticleZoomImage
import com.app.mrds.core.ui.component.media.GalleryImage
import com.app.mrds.core.ui.component.media.MediaGalleryViewer
import com.app.mrds.core.ui.component.EmptyState
import com.app.mrds.core.ui.component.ErrorState
import com.app.mrds.core.ui.component.VerticalScrollbar
import com.app.mrds.core.ui.component.PostListSkeleton
import com.app.mrds.core.ui.component.media.VideoPlayerFullscreenDialog
import com.app.mrds.core.ui.component.media.formatDurationMs
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons
import com.app.mrds.core.ui.theme.ThemeExtras
import com.app.mrds.core.ui.theme.tintColorSchemeForCover
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.openani.mediamp.compose.rememberMediampPlayer

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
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
        val activeVideoSession = state.activeVideo
        val videoPlayer = if (activeVideoSession != null) rememberMediampPlayer() else null
        if (videoPlayer != null) {
            DetailVideoPlaybackHost(state = state, player = videoPlayer, onAction = onAction)
        }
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
                            AppIcon(AppIcons.ArrowBack, contentDescription = "返回")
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
                                AppIcon(
                                    symbol = if (state.isImmersiveFullscreen) {
                                        AppIcons.CloseFullscreen
                                    } else {
                                        AppIcons.OpenInFull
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
                            ErrorState(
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
                                                    AppIcon(AppIcons.Close, contentDescription = "关闭", modifier = Modifier.size(18.dp))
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
                                            DetailHeader(
                                                detail = state.detail,
                                                onCategory = { slug, name ->
                                                    onAction(DetailUiAction.OpenCategory(slug, name))
                                                },
                                                onTag = { slug, label ->
                                                    onAction(DetailUiAction.OpenTag(slug, label))
                                                },
                                            )
                                        }

                                        items(blocks, key = { it.blockId }) { block ->
                                            DetailBlockContent(
                                                block = block,
                                                bodyTextSizeSp = state.bodyTextSizeSp,
                                                imageLoader = imageLoader,
                                                onOpenImage = { onAction(DetailUiAction.OpenImage(it)) },
                                                videoContent = { video ->
                                                    DetailVideoBlock(
                                                        block = video,
                                                        state = state,
                                                        player = videoPlayer,
                                                        selectVideoUrl = selectVideoUrl,
                                                        onAction = onAction,
                                                    )
                                                },
                                            )
                                        }
                                    }
                                    VerticalScrollbar(
                                        listState = listState,
                                        modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                                    )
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
                            color = ThemeExtras.semantic.hairlineDivider,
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
            val galleryImages = blocks.filterIsInstance<PostBlock.Image>().map { GalleryImage.Remote(it.url) }
            val lightboxIndex = galleryImages.indexOfFirst { it is GalleryImage.Remote && it.url == lightboxUrl }
            Dialog(
                onDismissRequest = { onAction(DetailUiAction.DismissLightbox) },
                properties = DialogProperties(usePlatformDefaultWidth = false),
            ) {
                MediaGalleryViewer(
                    images = galleryImages,
                    initialIndex = lightboxIndex,
                    imageLoader = imageLoader,
                    onClose = { onAction(DetailUiAction.DismissLightbox) },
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
