package com.app.mrds.feature.detail.presentation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.app.mrds.core.model.DownloadKind
import com.app.mrds.core.model.DownloadTask
import com.app.mrds.core.model.PostBlock
import com.app.mrds.core.ui.component.media.VideoPlayerBox
import com.app.mrds.core.ui.component.media.VideoDownloadControl
import com.app.mrds.core.ui.component.media.VideoPlaybackConnection
import com.app.mrds.core.ui.icon.AppIcons
import org.openani.mediamp.MediampPlayer

internal fun List<DownloadTask>.videoDownloadTask(mediaId: String): DownloadTask? =
    firstOrNull { it.mediaId == mediaId && it.kind != DownloadKind.POST }

/**
 * 详情正文中的视频块：把详情自己的 state/action 翻译成通用视频组件的值参数。
 */
@Composable
internal fun DetailVideoBlock(
    block: PostBlock.Video,
    state: DetailUiState,
    player: MediampPlayer?,
    selectVideoUrl: (PostBlock.Video) -> String,
    onAction: (DetailUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val session = state.activeVideo?.takeIf { it.mediaId == block.mediaId }
    val downloadTask = state.postTasks.videoDownloadTask(block.mediaId)

    when {
        session == null -> VideoPlayCard(
            downloadTask = downloadTask,
            onPlay = { onAction(DetailUiAction.ClickVideo(block.mediaId, selectVideoUrl(block))) },
            onDownload = { onAction(DetailUiAction.DownloadVideo(block.mediaId)) },
            modifier = modifier,
        )
        state.videoFullscreen -> Surface(
            modifier = modifier.fillMaxWidth().aspectRatio(16f / 9f),
            shape = RoundedCornerShape(14.dp),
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
            modifier = modifier,
        )
        else -> Unit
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

@Composable
private fun VideoPlayCard(
    downloadTask: DownloadTask?,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth().aspectRatio(16f / 9f),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Box(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxSize().clickable(onClick = onPlay),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Icon(
                        imageVector = AppIcons.PlayArrow,
                        contentDescription = "播放视频",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(14.dp).size(32.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text("点击播放视频", style = MaterialTheme.typography.titleSmall)
                Text(
                    "支持全屏、进度与倍速",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            VideoDownloadControl(
                task = downloadTask,
                onDownload = onDownload,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
            )
        }
    }
}
