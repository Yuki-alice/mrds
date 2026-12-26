package com.app.mrds.feature.detail.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.DownloadKind
import com.app.mrds.core.model.DownloadTask
import com.app.mrds.core.model.PostBlock
import com.app.mrds.core.ui.component.media.VideoDownloadControl
import com.app.mrds.core.ui.component.media.VideoPlaybackConnection
import com.app.mrds.core.ui.component.media.VideoPlayerBox
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons
import com.app.mrds.core.ui.theme.MediaColors
import org.openani.mediamp.MediampPlayer

internal fun List<DownloadTask>.videoDownloadTask(mediaId: String): DownloadTask? =
    firstOrNull { it.mediaId == mediaId && it.kind != DownloadKind.POST }

/** 内联视频块圆角：宽屏 5dp（.player），手机 0（.phone .copy .player）。 */
internal fun detailVideoCorner(isCompact: Boolean): Dp = if (isCompact) 0.dp else 5.dp

/**
 * 详情正文中的视频块：把详情自己的 state/action 翻译成通用视频组件的值参数。
 * 视频永远留在原文 block 的位置内联播放，不置顶、不自动连播。
 */
@Composable
internal fun DetailVideoBlock(
    block: PostBlock.Video,
    imageLoader: ArticleImageLoader,
    posterUrl: String?,
    state: DetailUiState,
    player: MediampPlayer?,
    selectVideoUrl: (PostBlock.Video) -> String,
    onAction: (DetailUiAction) -> Unit,
    isCompact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val session = state.activeVideo?.takeIf { it.mediaId == block.mediaId }
    val downloadTask = state.postTasks.videoDownloadTask(block.mediaId)

    when {
        session == null -> VideoPlayCard(
            posterUrl = posterUrl,
            imageLoader = imageLoader,
            isCompact = isCompact,
            downloadTask = downloadTask,
            cornerRadius = detailVideoCorner(isCompact),
            onPlay = { onAction(DetailUiAction.ClickVideo(block.mediaId, selectVideoUrl(block))) },
            onDownload = { onAction(DetailUiAction.DownloadVideo(block.mediaId)) },
            modifier = modifier,
        )
        player != null && state.videoFullscreen -> Surface(
            modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(detailVideoCorner(isCompact))),
            shape = RoundedCornerShape(detailVideoCorner(isCompact)),
            color = Color.Black,
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("正在全屏播放", color = Color.White, style = MaterialTheme.typography.labelLarge)
            }
        }
        player != null -> VideoPlayerBox(
            player = player,
            showRestartHint = session.showRestartHint,
            downloadTask = downloadTask,
            onToggleFullscreen = { onAction(DetailUiAction.ToggleVideoFullscreen) },
            onDownload = { onAction(DetailUiAction.DownloadVideo(block.mediaId)) },
            onRetry = { onAction(DetailUiAction.RetryVideo) },
            onRestart = { onAction(DetailUiAction.RestartActiveVideo) },
            onClose = { onAction(DetailUiAction.CloseVideoPlayer) },
            onSaveCheckpoint = { positionMs, playing ->
                onAction(DetailUiAction.SaveVideoCheckpoint(block.mediaId, positionMs, playing))
            },
            cornerRadius = detailVideoCorner(isCompact),
            modifier = modifier,
        )
        else -> VideoPreparingCard(
            isCompact = isCompact,
            cornerRadius = detailVideoCorner(isCompact),
            onClose = { onAction(DetailUiAction.CloseVideoPlayer) },
            modifier = modifier,
        )
    }
}

/** Native runtime or player instance is still being prepared: visible loading card with cancel. */
@Composable
private fun VideoPreparingCard(
    isCompact: Boolean,
    cornerRadius: Dp,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(cornerRadius))
            .background(MediaColors.playerBackdrop),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
        Surface(
            onClick = onClose,
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.55f),
            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(40.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                AppIcon(AppIcons.Close, contentDescription = "关闭播放器", tint = Color.White)
            }
        }
    }
}

/** 详情会话 → 通用播放连接：只保留 detail 的 action 映射。 */
@Composable
internal fun DetailVideoPlaybackHost(
    state: DetailUiState,
    player: MediampPlayer,
    onAction: (DetailUiAction) -> Unit,
) {
    val session = state.activeVideo
    if (session == null) {
        VideoPlaybackConnection(
            player = player,
            uri = null,
            startPositionMs = 0L,
            reloadToken = state.videoReloadToken,
            onCheckpoint = { _, _ -> },
            onClearCheckpoint = {},
        )
        return
    }
    VideoPlaybackConnection(
        player = player,
        uri = session.uri,
        startPositionMs = session.startPositionMs,
        reloadToken = state.videoReloadToken,
        onCheckpoint = { positionMs, playing ->
            onAction(DetailUiAction.SaveVideoCheckpoint(session.mediaId, positionMs, playing))
        },
        onClearCheckpoint = { onAction(DetailUiAction.ClearVideoCheckpoint(session.mediaId)) },
    )
}

/**
 * 未播放的内联视频：16:9 深色海报面 + 居中大播放按钮（.mid .play）。
 * PostBlock.Video 没有封面/时长字段，因此不画时长角标；播放后由 VideoPlayerBox 显示真实进度。
 */
@Composable
private fun VideoPlayCard(
    posterUrl: String?,
    imageLoader: ArticleImageLoader,
    isCompact: Boolean,
    downloadTask: DownloadTask?,
    cornerRadius: Dp,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(cornerRadius))
            .background(MediaColors.playerBackdrop)
            .clickable(onClick = onPlay),
    ) {
        // The post cover is artwork for the first video, never a generated frame or duration.
        if (posterUrl != null) {
            val request = remember(imageLoader, posterUrl) { imageLoader.request(posterUrl, previewSize = 960) }
            AsyncImage(
                model = request,
                imageLoader = imageLoader.coil,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.16f)))
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Surface(
                shape = RoundedCornerShape(if (isCompact) 20.dp else 24.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(if (isCompact) 54.dp else 68.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    AppIcon(
                        symbol = AppIcons.PlayArrow,
                        filled = true,
                        contentDescription = "播放视频",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(if (isCompact) 29.dp else 36.dp),
                    )
                }
            }
        }
        VideoDownloadControl(
            task = downloadTask,
            onDownload = onDownload,
            tint = Color.White,
            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                .clip(RoundedCornerShape(24.dp)).background(Color.Black.copy(alpha = 0.48f)),
        )
    }
}
