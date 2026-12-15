package com.app.mrds.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.app.mrds.core.model.DownloadState
import com.app.mrds.core.model.DownloadTask
import com.app.mrds.core.ui.icon.MrdsIcons
import com.app.mrds.core.ui.theme.MrdsThemeExtras
import kotlinx.coroutines.delay
import org.openani.mediamp.MediaStatus
import org.openani.mediamp.MediampPlayer
import org.openani.mediamp.PlayerState
import org.openani.mediamp.compose.MediampPlayerSurface
import org.openani.mediamp.features.PlaybackSpeed
import org.openani.mediamp.isLoadingOrBuffering
import org.openani.mediamp.togglePlayWhenReady
import kotlin.math.abs

@Composable
internal fun VideoPlayerStatusOverlay(
    state: PlayerState,
    onRetry: () -> Unit,
    onReplay: (() -> Unit)? = null,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when {
            state.mediaStatus is MediaStatus.Error -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(MrdsIcons.ErrorOutline, contentDescription = null, tint = Color.White)
                Text("视频加载失败", color = Color.White, style = MaterialTheme.typography.labelLarge)
                TextButton(onClick = onRetry) { Text("重试") }
            }
            state.isLoadingOrBuffering -> CircularProgressIndicator(color = Color.White)
            state.mediaStatus == MediaStatus.Ended -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("播放结束", color = Color.White, style = MaterialTheme.typography.labelLarge)
                if (onReplay != null) {
                    TextButton(onClick = onReplay) { Text("重播") }
                }
            }
        }
    }
}

@Composable
internal fun VideoControlBar(
    player: MediampPlayer,
    state: PlayerState,
    positionMs: Long,
    durationMs: Long,
    isFullscreen: Boolean,
    downloadTask: DownloadTask?,
    onToggleFullscreen: () -> Unit,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier,
    showDownload: Boolean = true,
) {
    var dragMillis by remember { mutableStateOf<Float?>(null) }
    val rangeEnd = durationMs.coerceAtLeast(1L).toFloat()
    val sliderValue = (dragMillis ?: positionMs.toFloat()).coerceIn(0f, rangeEnd)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MrdsThemeExtras.semantic.mediaScrim)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { player.togglePlayWhenReady() }) {
            Icon(
                imageVector = if (state.playWhenReady) MrdsIcons.Pause else MrdsIcons.PlayArrow,
                contentDescription = if (state.playWhenReady) "暂停" else "播放",
                tint = Color.White,
            )
        }
        Text(formatDurationMs(positionMs), color = Color.White, style = MaterialTheme.typography.labelSmall)
        Slider(
            value = sliderValue,
            onValueChange = { dragMillis = it },
            onValueChangeFinished = {
                dragMillis?.let { player.seekTo(it.toLong()) }
                dragMillis = null
            },
            valueRange = 0f..rangeEnd,
            enabled = durationMs > 0L,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
        )
        Text(formatDurationMs(durationMs), color = Color.White, style = MaterialTheme.typography.labelSmall)
        PlaybackSpeedButton(player = player, tint = Color.White)
        IconButton(onClick = onToggleFullscreen) {
            Icon(
                imageVector = if (isFullscreen) MrdsIcons.CloseFullscreen else MrdsIcons.OpenInFull,
                contentDescription = if (isFullscreen) "退出全屏" else "全屏播放",
                tint = Color.White,
            )
        }
        if (showDownload) {
            VideoDownloadControl(task = downloadTask, onDownload = onDownload, tint = Color.White)
        }
    }
}

@Composable
private fun PlaybackSpeedButton(player: MediampPlayer, tint: Color) {
    val feature = player.features[PlaybackSpeed.Key] ?: return
    val speed by feature.valueFlow.collectAsState(initial = feature.value)
    val speeds = remember { listOf(0.75f, 1f, 1.25f, 1.5f, 2f) }
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(
            onClick = { expanded = true },
            contentPadding = PaddingValues(horizontal = 6.dp),
        ) {
            Text(
                text = if (speed == speed.toInt().toFloat()) "${speed.toInt()}x" else "${speed}x",
                color = tint,
                style = MaterialTheme.typography.labelMedium,
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            speeds.forEach { candidate ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = if (candidate == candidate.toInt().toFloat()) "${candidate.toInt()}x" else "${candidate}x",
                            fontWeight = if (abs(candidate - speed) < 0.01f) androidx.compose.ui.text.font.FontWeight.Bold else null,
                        )
                    },
                    onClick = {
                        feature.set(candidate)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
internal fun VideoDownloadControl(
    task: DownloadTask?,
    onDownload: () -> Unit,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    when (task?.state) {
        DownloadState.COMPLETED -> Box(modifier.size(40.dp), contentAlignment = Alignment.Center) {
            Icon(MrdsIcons.CheckCircle, contentDescription = "视频已下载", tint = tint)
        }
        DownloadState.RUNNING, DownloadState.QUEUED, DownloadState.PAUSED -> Box(
            modifier.size(40.dp),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = tint)
        }
        else -> IconButton(onClick = onDownload, modifier = modifier) {
            Icon(MrdsIcons.Download, contentDescription = "下载视频", tint = tint)
        }
    }
}

/**
 * 详情内联视频框：surface + 控件层。参数全部为通用值，不依赖任何 feature 的 UiState。
 */
@Composable
internal fun MrdsVideoPlayerBox(
    player: MediampPlayer,
    showRestartHint: Boolean,
    downloadTask: DownloadTask?,
    onToggleFullscreen: () -> Unit,
    onDownload: () -> Unit,
    onRetry: () -> Unit,
    onRestart: () -> Unit,
    onClose: () -> Unit,
    onSaveCheckpoint: (positionMs: Long, playing: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val playerState by player.state.collectAsState()
    val properties by player.mediaProperties.collectAsState()
    val position by player.currentPositionMillis.collectAsState()
    val durationMs = properties?.durationMillis ?: 0L
    var restartHintVisible by remember(showRestartHint) { mutableStateOf(showRestartHint) }
    var controlsVisible by remember { mutableStateOf(true) }
    var controlsEpoch by remember { mutableStateOf(0) }
    var seekPreviewMs by remember { mutableStateOf<Long?>(null) }
    var dragStartMs by remember { mutableStateOf(0L) }

    LaunchedEffect(showRestartHint) {
        if (showRestartHint) {
            restartHintVisible = true
            delay(4_000)
            restartHintVisible = false
        }
    }

    LaunchedEffect(controlsEpoch, playerState.playWhenReady, playerState.mediaStatus) {
        if (controlsVisible && playerState.playWhenReady && playerState.mediaStatus == MediaStatus.Ready) {
            delay(3_000)
            controlsVisible = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        if (controlsVisible) {
                            controlsVisible = false
                        } else {
                            controlsVisible = true
                            controlsEpoch += 1
                        }
                    },
                    onDoubleTap = {
                        player.togglePlayWhenReady()
                        controlsVisible = true
                        controlsEpoch += 1
                    },
                )
            }
            .pointerInput(durationMs) {
                detectHorizontalDragGestures(
                    onDragStart = {
                        dragStartMs = player.currentPositionMillis.value
                        controlsVisible = true
                        controlsEpoch += 1
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        if (durationMs > 0L) {
                            val next = (seekPreviewMs ?: dragStartMs) + (dragAmount * durationMs / size.width).toLong()
                            seekPreviewMs = next.coerceIn(0L, durationMs)
                        }
                    },
                    onDragEnd = {
                        seekPreviewMs?.let { player.seekTo(it) }
                        seekPreviewMs = null
                    },
                    onDragCancel = { seekPreviewMs = null },
                )
            },
    ) {
        MediampPlayerSurface(mediampPlayer = player, modifier = Modifier.fillMaxSize())
        VideoPlayerStatusOverlay(
            state = playerState,
            onRetry = onRetry,
            onReplay = {
                player.seekTo(0L)
                player.play()
            },
        )
        if (controlsVisible) {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent, Color.Black.copy(alpha = 0.7f)),
                    ),
                ),
            )
            IconButton(
                onClick = {
                    if (playerState.mediaStatus == MediaStatus.Ready) {
                        onSaveCheckpoint(player.currentPositionMillis.value, false)
                    }
                    onClose()
                },
                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
            ) {
                Icon(MrdsIcons.Close, contentDescription = "关闭播放器", tint = Color.White)
            }
            if (!playerState.playWhenReady && playerState.mediaStatus == MediaStatus.Ready) {
                IconButton(
                    onClick = {
                        player.togglePlayWhenReady()
                        controlsEpoch += 1
                    },
                    modifier = Modifier
                        .align(Alignment.Center)
                        .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                        .size(60.dp),
                ) {
                    Icon(MrdsIcons.PlayArrow, contentDescription = "播放", tint = Color.White, modifier = Modifier.size(36.dp))
                }
            }
            if (restartHintVisible) {
                FilledTonalButton(
                    onClick = {
                        restartHintVisible = false
                        onRestart()
                    },
                    modifier = Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = 56.dp),
                ) {
                    Text("从头播放")
                }
            }
            VideoControlBar(
                player = player,
                state = playerState,
                positionMs = position,
                durationMs = durationMs,
                isFullscreen = false,
                downloadTask = downloadTask,
                onToggleFullscreen = onToggleFullscreen,
                onDownload = onDownload,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
        seekPreviewMs?.let { preview ->
            Surface(
                modifier = Modifier.align(Alignment.Center),
                shape = RoundedCornerShape(8.dp),
                color = Color.Black.copy(alpha = 0.65f),
            ) {
                Text(
                    text = "${formatDurationMs(preview)} / ${formatDurationMs(durationMs)}",
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
internal fun VideoPlayerFullscreenDialog(
    player: MediampPlayer,
    title: String,
    downloadTask: DownloadTask?,
    onExitFullscreen: () -> Unit,
    onDownload: () -> Unit,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    onSaveCheckpoint: (positionMs: Long, playing: Boolean) -> Unit,
) {
    Dialog(
        onDismissRequest = onExitFullscreen,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
            MrdsVideoPlayerFullscreenContent(
                player = player,
                title = title,
                downloadTask = downloadTask,
                onExitFullscreen = onExitFullscreen,
                onDownload = onDownload,
                onRetry = onRetry,
                onClose = onClose,
                onSaveCheckpoint = onSaveCheckpoint,
            )
        }
    }
}

@Composable
internal fun MrdsVideoPlayerFullscreenContent(
    player: MediampPlayer,
    title: String,
    downloadTask: DownloadTask?,
    onExitFullscreen: () -> Unit,
    onDownload: () -> Unit,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    onSaveCheckpoint: (positionMs: Long, playing: Boolean) -> Unit,
    showTopBar: Boolean = true,
) {
    val playerState by player.state.collectAsState()
    val properties by player.mediaProperties.collectAsState()
    val position by player.currentPositionMillis.collectAsState()
    val durationMs = properties?.durationMillis ?: 0L
    var controlsVisible by remember { mutableStateOf(true) }
    var controlsEpoch by remember { mutableStateOf(0) }
    var seekPreviewMs by remember { mutableStateOf<Long?>(null) }
    var dragStartMs by remember { mutableStateOf(0L) }

    LaunchedEffect(controlsEpoch, playerState.playWhenReady, playerState.mediaStatus) {
        if (controlsVisible && playerState.playWhenReady && playerState.mediaStatus == MediaStatus.Ready) {
            delay(3_000)
            controlsVisible = false
        }
    }

    Box(
        Modifier.fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        if (controlsVisible) {
                            controlsVisible = false
                        } else {
                            controlsVisible = true
                            controlsEpoch += 1
                        }
                    },
                    onDoubleTap = {
                        player.togglePlayWhenReady()
                        controlsVisible = true
                        controlsEpoch += 1
                    },
                )
            }
            .pointerInput(durationMs) {
                detectHorizontalDragGestures(
                    onDragStart = {
                        dragStartMs = player.currentPositionMillis.value
                        controlsVisible = true
                        controlsEpoch += 1
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        if (durationMs > 0L) {
                            val next = (seekPreviewMs ?: dragStartMs) + (dragAmount * durationMs / size.width).toLong()
                            seekPreviewMs = next.coerceIn(0L, durationMs)
                        }
                    },
                    onDragEnd = {
                        seekPreviewMs?.let { player.seekTo(it) }
                        seekPreviewMs = null
                    },
                    onDragCancel = { seekPreviewMs = null },
                )
            },
    ) {
        MediampPlayerSurface(mediampPlayer = player, modifier = Modifier.fillMaxSize())
        VideoPlayerStatusOverlay(
            state = playerState,
            onRetry = onRetry,
            onReplay = {
                player.seekTo(0L)
                player.play()
            },
        )
        if (controlsVisible) {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent, Color.Black.copy(alpha = 0.7f)),
                    ),
                ),
            )
            if (showTopBar) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onExitFullscreen) {
                        Icon(MrdsIcons.ArrowBack, contentDescription = "退出全屏", tint = Color.White)
                    }
                    Text(
                        text = title,
                        color = Color.White,
                        maxLines = 1,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            if (playerState.mediaStatus == MediaStatus.Ready) {
                                onSaveCheckpoint(player.currentPositionMillis.value, false)
                            }
                            onClose()
                        },
                    ) {
                        Icon(MrdsIcons.Close, contentDescription = "关闭播放器", tint = Color.White)
                    }
                }
            }
            if (!playerState.playWhenReady && playerState.mediaStatus == MediaStatus.Ready) {
                IconButton(
                    onClick = {
                        player.togglePlayWhenReady()
                        controlsEpoch += 1
                    },
                    modifier = Modifier
                        .align(Alignment.Center)
                        .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                        .size(72.dp),
                ) {
                    Icon(MrdsIcons.PlayArrow, contentDescription = "播放", tint = Color.White, modifier = Modifier.size(44.dp))
                }
            }
            VideoControlBar(
                player = player,
                state = playerState,
                positionMs = position,
                durationMs = durationMs,
                isFullscreen = true,
                downloadTask = downloadTask,
                onToggleFullscreen = onExitFullscreen,
                onDownload = onDownload,
                modifier = Modifier.align(Alignment.BottomCenter),
                showDownload = downloadTask != null,
            )
        }
        seekPreviewMs?.let { preview ->
            Surface(
                modifier = Modifier.align(Alignment.Center),
                shape = RoundedCornerShape(8.dp),
                color = Color.Black.copy(alpha = 0.65f),
            ) {
                Text(
                    text = "${formatDurationMs(preview)} / ${formatDurationMs(durationMs)}",
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}

internal fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    val secStr = if (sec < 10) "0$sec" else "$sec"
    return "$min:$secStr"
}
