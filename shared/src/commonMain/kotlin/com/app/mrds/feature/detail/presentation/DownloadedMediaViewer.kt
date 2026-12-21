package com.app.mrds.feature.detail.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.ui.component.media.GalleryImage
import com.app.mrds.core.ui.component.media.MediaGalleryViewer
import com.app.mrds.core.ui.component.media.VideoPlayerFullscreenContent
import com.app.mrds.core.ui.component.media.VideoPlaybackConnection
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons
import com.app.mrds.core.ui.theme.ThemeExtras
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import org.openani.mediamp.compose.rememberMediampPlayer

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
    Surface(modifier = modifier.fillMaxSize(), color = Color.Black) {
        Box(Modifier.fillMaxSize()) {
            when {
                state.isLoading -> CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = Color.White,
                )
                state.errorMessage != null -> Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(state.errorMessage, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { onAction(DownloadedMediaViewerUiAction.Retry) }) { Text("重试") }
                }
                state.isVideo -> DownloadedVideoViewer(state = state, onBack = onBack)
                else -> {
                    val path = state.absolutePath
                    if (path != null) {
                        MediaGalleryViewer(
                            images = listOf(GalleryImage.Local(path)),
                            initialIndex = 0,
                            imageLoader = imageLoader,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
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
        }
    }
}

@Composable
private fun DownloadedVideoViewer(
    state: DownloadedMediaViewerUiState,
    onBack: () -> Unit,
) {
    val path = state.absolutePath ?: return
    val player = rememberMediampPlayer()
    val uri = remember(path) { path.toFileUri() }
    var reloadToken by remember(path) { mutableStateOf(0) }

    VideoPlaybackConnection(
        player = player,
        uri = uri,
        startPositionMs = 0L,
        reloadToken = reloadToken,
        onCheckpoint = { _, _ -> },
        onClearCheckpoint = {},
    )
    VideoPlayerFullscreenContent(
        player = player,
        title = state.title,
        downloadTask = null,
        onExitFullscreen = onBack,
        onDownload = {},
        onRetry = { reloadToken += 1 },
        onClose = onBack,
        onSaveCheckpoint = { _, _ -> },
        showTopBar = false,
    )
}
