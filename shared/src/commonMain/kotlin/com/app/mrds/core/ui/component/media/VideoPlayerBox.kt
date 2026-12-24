package com.app.mrds.core.ui.component.media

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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.focusable
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.app.mrds.core.model.DownloadState
import com.app.mrds.core.model.DownloadTask
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons
import com.app.mrds.core.ui.theme.ThemeExtras
import kotlin.time.Clock
import kotlin.math.abs
import kotlinx.coroutines.delay
import org.openani.mediamp.MediaStatus
import org.openani.mediamp.MediampPlayer
import org.openani.mediamp.PlayerState
import org.openani.mediamp.compose.MediampPlayerSurface
import org.openani.mediamp.features.PlaybackSpeed
import org.openani.mediamp.isLoadingOrBuffering
import org.openani.mediamp.togglePlayWhenReady

/**
 * 详情内联视频框：surface + 控件层。参数全部为通用值，不依赖任何 feature 的 UiState。
 */
@Composable
internal fun VideoPlayerBox(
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
    cornerRadius: Dp = 5.dp,
) {
    val playerState by player.state.collectAsState()
    val properties by player.mediaProperties.collectAsState()
    val durationMs = properties?.durationMillis ?: 0L
    var restartHintVisible by remember(showRestartHint) { mutableStateOf(showRestartHint) }
    var controlsVisible by remember { mutableStateOf(true) }
    var controlsEpoch by remember { mutableStateOf(0) }
    var seekPreviewMs by remember { mutableStateOf<Long?>(null) }
    var dragStartMs by remember { mutableStateOf(0L) }
    val focusRequester = remember { FocusRequester() }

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
            .clip(RoundedCornerShape(cornerRadius))
            .background(Color.Black)
            .focusRequester(focusRequester)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown ||
                    event.isCtrlPressed || event.isMetaPressed || event.isAltPressed
                ) {
                    return@onPreviewKeyEvent false
                }
                when (playerKeyActionFor(event.key)) {
                    null, PlayerKeyAction.ExitFullscreen -> false
                    PlayerKeyAction.TogglePlayPause -> {
                        player.togglePlayWhenReady()
                        controlsVisible = true
                        controlsEpoch += 1
                        true
                    }
                    PlayerKeyAction.SeekBack -> {
                        player.seekTo(
                            seekTargetWithin(player.currentPositionMillis.value, -10_000L, durationMs),
                        )
                        controlsVisible = true
                        controlsEpoch += 1
                        true
                    }
                    PlayerKeyAction.SeekForward -> {
                        player.seekTo(
                            seekTargetWithin(player.currentPositionMillis.value, 10_000L, durationMs),
                        )
                        controlsVisible = true
                        controlsEpoch += 1
                        true
                    }
                    PlayerKeyAction.ToggleFullscreen -> {
                        onToggleFullscreen()
                        true
                    }
                }
            }
            .focusable()
            .semantics {
                contentDescription = "视频播放器"
                stateDescription = if (playerState.playWhenReady) "播放中" else "已暂停"
                onClick(label = if (controlsVisible) "隐藏播放控件" else "显示播放控件") {
                    if (controlsVisible) {
                        controlsVisible = false
                    } else {
                        controlsVisible = true
                        controlsEpoch += 1
                    }
                    true
                }
                customActions = listOf(
                    CustomAccessibilityAction(if (playerState.playWhenReady) "暂停" else "播放") {
                        player.togglePlayWhenReady()
                        controlsVisible = true
                        controlsEpoch += 1
                        true
                    },
                )
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        runCatching { focusRequester.requestFocus() }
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
            }
            .pointerInput(Unit) {
                // Pointer hover wakes controls on desktop without per-frame recompositions.
                var lastWakeMs = Long.MIN_VALUE
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type == PointerEventType.Move || event.type == PointerEventType.Enter) {
                            val now = Clock.System.now().toEpochMilliseconds()
                            if (!controlsVisible || now - lastWakeMs >= 500L) {
                                lastWakeMs = now
                                controlsVisible = true
                                controlsEpoch += 1
                            }
                        }
                    }
                }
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
                AppIcon(AppIcons.Close, contentDescription = "关闭播放器", tint = Color.White)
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
                    AppIcon(AppIcons.PlayArrow, filled = true, contentDescription = "播放", tint = Color.White, modifier = Modifier.size(36.dp))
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
            VideoPositionedControlBar(
                player = player,
                state = playerState,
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

/** Isolates high-frequency position ticks to the control bar; player surface and root never recompose for them. */
@Composable
internal fun VideoPositionedControlBar(
    player: MediampPlayer,
    state: PlayerState,
    durationMs: Long,
    isFullscreen: Boolean,
    downloadTask: DownloadTask?,
    onToggleFullscreen: () -> Unit,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier,
    showDownload: Boolean = true,
) {
    val position by player.currentPositionMillis.collectAsState()
    VideoControlBar(
        player = player,
        state = state,
        positionMs = position,
        durationMs = durationMs,
        isFullscreen = isFullscreen,
        downloadTask = downloadTask,
        onToggleFullscreen = onToggleFullscreen,
        onDownload = onDownload,
        modifier = modifier,
        showDownload = showDownload,
    )
}
