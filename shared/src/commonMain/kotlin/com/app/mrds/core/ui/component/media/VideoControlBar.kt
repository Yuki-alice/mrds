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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.app.mrds.core.model.DownloadState
import com.app.mrds.core.model.DownloadTask
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons
import com.app.mrds.core.ui.theme.ThemeExtras
import kotlin.math.abs
import kotlinx.coroutines.delay
import org.openani.mediamp.MediaStatus
import org.openani.mediamp.MediampPlayer
import org.openani.mediamp.PlayerState
import org.openani.mediamp.compose.MediampPlayerSurface
import org.openani.mediamp.features.PlaybackSpeed
import org.openani.mediamp.isLoadingOrBuffering
import org.openani.mediamp.togglePlayWhenReady

/** Keyboard actions scoped to a focused player surface (never global page Back). */
internal enum class PlayerKeyAction {
    TogglePlayPause,
    SeekBack,
    SeekForward,
    ToggleFullscreen,
    ExitFullscreen,
}

internal fun playerKeyActionFor(key: Key): PlayerKeyAction? = when {
    key == Key.Spacebar || key == Key.K -> PlayerKeyAction.TogglePlayPause
    key == Key.DirectionLeft -> PlayerKeyAction.SeekBack
    key == Key.DirectionRight -> PlayerKeyAction.SeekForward
    key == Key.F -> PlayerKeyAction.ToggleFullscreen
    key == Key.Escape -> PlayerKeyAction.ExitFullscreen
    else -> null
}

/** Clamped seek target in milliseconds; unknown/non-positive duration resolves to the start. */
internal fun seekTargetWithin(currentMs: Long, deltaMs: Long, durationMs: Long): Long {
    if (durationMs <= 0L) return 0L
    return (currentMs + deltaMs).coerceIn(0L, durationMs)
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
            .background(ThemeExtras.semantic.mediaScrim)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { player.togglePlayWhenReady() }) {
            AppIcon(
                symbol = if (state.playWhenReady) AppIcons.Pause else AppIcons.PlayArrow,
                filled = true,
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
            AppIcon(
                symbol = if (isFullscreen) AppIcons.CloseFullscreen else AppIcons.Fullscreen,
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
            AppIcon(AppIcons.CheckCircle, contentDescription = "视频已下载", tint = tint)
        }
        DownloadState.RUNNING, DownloadState.QUEUED, DownloadState.PAUSED -> Box(
            modifier.size(40.dp),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = tint)
        }
        else -> IconButton(onClick = onDownload, modifier = modifier) {
            AppIcon(AppIcons.Download, contentDescription = "下载视频", tint = tint)
        }
    }
}
