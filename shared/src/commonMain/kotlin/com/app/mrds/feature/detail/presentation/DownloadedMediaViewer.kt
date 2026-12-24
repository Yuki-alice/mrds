package com.app.mrds.feature.detail.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.ui.component.media.VideoPlaybackConnection
import com.app.mrds.core.ui.component.media.VideoPlayerFullscreenContent
import com.app.mrds.core.ui.component.rememberArticleZoomState
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons
import com.app.mrds.core.ui.theme.ThemeExtras
import com.app.mrds.feature.detail.presentation.model.DownloadedViewerImage
import com.github.panpf.zoomimage.CoilZoomAsyncImage
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.readBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import org.openani.mediamp.compose.rememberMediampPlayer

/** 定稿 wide-gallery 的深色底：.galleryScene{--base:#101211}。 */
private val GalleryBackground = Color(0xFF101211)

@Composable
internal fun DownloadedMediaViewerRoute(
    postId: String,
    mediaId: String,
    isVideo: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DownloadedMediaViewerViewModel = koinViewModel(
        key = "downloaded-media-$postId-$mediaId",
        parameters = { parametersOf(postId, mediaId, isVideo) },
    ),
    imageLoader: ArticleImageLoader = koinInject(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    DownloadedMediaViewerScreen(
        state = state,
        imageLoader = imageLoader,
        onAction = viewModel::onAction,
        onBack = onBack,
        modifier = modifier,
    )
}

@Composable
internal fun DownloadedMediaViewerScreen(
    state: DownloadedMediaViewerUiState,
    imageLoader: ArticleImageLoader,
    onAction: (DownloadedMediaViewerUiAction) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize(), color = GalleryBackground) {
        Box(Modifier.fillMaxSize()) {
            when {
                state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White)
                }
                state.errorMessage != null -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(state.errorMessage, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { onAction(DownloadedMediaViewerUiAction.Retry) }) { Text("重试") }
                    }
                    Box(Modifier.align(Alignment.TopStart).statusBarsPadding()) {
                        IconButton(onClick = onBack) {
                            AppIcon(AppIcons.ArrowBack, contentDescription = "返回", tint = Color.White)
                        }
                    }
                }
                state.isVideo -> {
                    DownloadedVideoViewer(state = state, onBack = onBack, onAction = onAction)
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .fillMaxWidth()
                            .background(ThemeExtras.semantic.mediaScrim)
                            .statusBarsPadding()
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onBack) {
                            AppIcon(AppIcons.ArrowBack, contentDescription = "返回", tint = Color.White)
                        }
                        if (state.title.isNotBlank()) {
                            Text(
                                text = state.title,
                                color = Color.White,
                                maxLines = 1,
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    if (state.videos.size > 1) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .statusBarsPadding()
                                .padding(top = 64.dp, start = 12.dp, end = 12.dp),
                            shape = RoundedCornerShape(24.dp),
                            color = ThemeExtras.semantic.mediaScrim,
                        ) {
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                itemsIndexed(
                                    items = state.videos,
                                    key = { _, video -> video.mediaId },
                                ) { index, video ->
                                    FilterChip(
                                        selected = video.mediaId == state.mediaId,
                                        onClick = {
                                            onAction(DownloadedMediaViewerUiAction.SelectVideo(video.mediaId))
                                        },
                                        label = { Text("视频 ${index + 1}") },
                                    )
                                }
                            }
                        }
                    }
                }
                else -> DownloadedImageGallery(state, imageLoader, onBack)
            }
        }
    }
}

/**
 * 离线图片查看：黑底、左上返回 + 「1 / N」页码、横向翻页，底部居中缩略图条（当前页白描边）——
 * 对齐定稿 wide-gallery。
 */
@Composable
private fun DownloadedImageGallery(
    state: DownloadedMediaViewerUiState,
    imageLoader: ArticleImageLoader,
    onBack: () -> Unit,
) {
    val images = state.images.ifEmpty { listOf(DownloadedViewerImage(state.mediaId, state.absolutePath.orEmpty())) }
    val startIndex = state.initialIndex.coerceIn(0, images.lastIndex)
    val pagerState = rememberPagerState(initialPage = startIndex, pageCount = { images.size })
    val scope = rememberCoroutineScope()
    val thumbnailListState = rememberLazyListState()

    LaunchedEffect(pagerState.currentPage) {
        if (images.size > 1) {
            thumbnailListState.animateScrollToItem(pagerState.currentPage)
        }
    }

    Box(Modifier.fillMaxSize()) {
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
            images.getOrNull(page)?.let { image ->
                LocalZoomPhoto(
                    path = image.absolutePath,
                    imageLoader = imageLoader,
                    modifier = Modifier.fillMaxSize(),
                    doubleTapScale = state.tallImageDoubleTapScale,
                )
            }
        }
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                AppIcon(AppIcons.ArrowBack, contentDescription = "返回", tint = Color.White)
            }
            Text(
                text = "${pagerState.currentPage + 1} / ${images.size}",
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium,
            )
        }
        if (images.size > 1) {
            LazyRow(
                state = thumbnailListState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 22.dp),
                contentPadding = PaddingValues(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                itemsIndexed(
                    items = images,
                    key = { index, image -> "${image.mediaId}-$index" },
                ) { index, image ->
                    val chosen = index == pagerState.currentPage
                    Box(
                        Modifier
                            .size(width = 73.dp, height = 54.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .then(
                                if (chosen) Modifier.border(2.dp, Color.White, RoundedCornerShape(5.dp))
                                else Modifier,
                            )
                            .clickable { scope.launch { pagerState.animateScrollToPage(index) } },
                    ) {
                        GalleryThumbnail(image.absolutePath, imageLoader)
                    }
                }
            }
        }
    }
}

@Composable
private fun LocalZoomPhoto(
    path: String,
    imageLoader: ArticleImageLoader,
    modifier: Modifier = Modifier,
    doubleTapScale: Float = 2.5f,
) {
    val bytes by produceState<ByteArray?>(initialValue = null, path) {
        value = runCatching {
            withContext(Dispatchers.IO) { PlatformFile(path).readBytes() }
        }.getOrNull()
    }
    if (bytes == null) {
        Box(modifier, contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Color.White) }
        return
    }
    CoilZoomAsyncImage(
        model = bytes,
        imageLoader = imageLoader.coil,
        contentDescription = null,
        modifier = modifier,
        zoomState = rememberArticleZoomState(imageLoader, doubleTapScale),
    )
}

@Composable
private fun GalleryThumbnail(path: String, imageLoader: ArticleImageLoader) {
    val bytes by produceState<ByteArray?>(initialValue = null, path) {
        value = runCatching {
            withContext(Dispatchers.IO) { PlatformFile(path).readBytes() }
        }.getOrNull()
    }
    if (bytes == null) {
        Box(Modifier.fillMaxSize().background(Color(0x22FFFFFF)))
    } else {
        AsyncImage(
            model = bytes,
            imageLoader = imageLoader.coil,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun DownloadedVideoViewer(
    state: DownloadedMediaViewerUiState,
    onBack: () -> Unit,
    onAction: (DownloadedMediaViewerUiAction) -> Unit,
) {
    val path = state.absolutePath ?: return
    val mediaId = state.mediaId
    key(mediaId) {
        DownloadedVideoPlayer(
            mediaId = mediaId,
            path = path,
            playbackUri = state.videos.firstOrNull { it.mediaId == mediaId }?.playbackUri,
            title = state.title,
            startPositionMs = state.videoStartPositionMs,
            onBack = onBack,
            onAction = onAction,
        )
    }
}

@Composable
private fun DownloadedVideoPlayer(
    mediaId: String,
    path: String,
    playbackUri: String?,
    title: String,
    startPositionMs: Long,
    onBack: () -> Unit,
    onAction: (DownloadedMediaViewerUiAction) -> Unit,
) {
    val player = rememberMediampPlayer()
    val uri = remember(path, playbackUri) { playbackUri ?: path.toFileUri() }
    var reloadToken by remember(mediaId) { mutableStateOf(0) }

    VideoPlaybackConnection(
        player = player,
        uri = uri,
        startPositionMs = startPositionMs,
        reloadToken = reloadToken,
        onCheckpoint = { positionMs, playing ->
            onAction(DownloadedMediaViewerUiAction.SaveVideoCheckpoint(mediaId, positionMs, playing))
        },
        onClearCheckpoint = {
            onAction(DownloadedMediaViewerUiAction.ClearVideoCheckpoint(mediaId))
        },
    )
    VideoPlayerFullscreenContent(
        player = player,
        title = title,
        downloadTask = null,
        onExitFullscreen = onBack,
        onDownload = {},
        onRetry = { reloadToken += 1 },
        onClose = onBack,
        onSaveCheckpoint = { positionMs, playing ->
            onAction(DownloadedMediaViewerUiAction.SaveVideoCheckpoint(mediaId, positionMs, playing))
        },
        showTopBar = false,
        showDownload = false,
    )
}
