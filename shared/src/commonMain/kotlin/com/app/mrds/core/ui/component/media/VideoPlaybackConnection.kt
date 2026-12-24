package com.app.mrds.core.ui.component.media

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import com.app.mrds.core.media.configureMediaPlayerNetworkTimeout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import org.openani.mediamp.MediaStatus
import org.openani.mediamp.MediampPlayer
import org.openani.mediamp.playUri

/**
 * 把「当前要播的 uri → MediampPlayer 的 playUri」和「播放状态 → 进度检查点回调」
 * 从具体页面里独立出来。详情页和下载查看器都只提供纯值回调，不再各自写一套。
 */
@Composable
internal fun VideoPlaybackConnection(
    player: MediampPlayer,
    uri: String?,
    startPositionMs: Long,
    reloadToken: Int,
    onCheckpoint: (positionMs: Long, playing: Boolean) -> Unit,
    onClearCheckpoint: () -> Unit,
) {
    val latestOnCheckpoint by rememberUpdatedState(onCheckpoint)
    val latestOnClearCheckpoint by rememberUpdatedState(onClearCheckpoint)

    LaunchedEffect(uri, startPositionMs, reloadToken) {
        if (uri == null) {
            player.stopPlayback()
            return@LaunchedEffect
        }
        try {
            configureMediaPlayerNetworkTimeout(player)
            player.playUri(uri = uri, playWhenReady = true, startPositionMillis = startPositionMs)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // MediaStatus.Error 会从 player.state 暴露给界面并展示重试，无需在这里处理。
        }
    }

    if (uri != null) {
        LaunchedEffect(player, uri) {
            try {
                combine(player.state, player.currentPositionMillis) { playerState, position ->
                    val bucket = if (playerState.playWhenReady) position / 5_000 else position
                    Triple(playerState.mediaStatus, playerState.playWhenReady, bucket)
                }.distinctUntilChanged().collect { (status, playWhenReady, _) ->
                    when (status) {
                        MediaStatus.Ended -> latestOnClearCheckpoint()
                        MediaStatus.Ready -> latestOnCheckpoint(
                            player.currentPositionMillis.value,
                            playWhenReady,
                        )
                        else -> Unit
                    }
                }
            } finally {
                withContext(NonCancellable) {
                    if (player.state.value.mediaStatus == MediaStatus.Ready) {
                        latestOnCheckpoint(player.currentPositionMillis.value, player.state.value.playWhenReady)
                    }
                }
            }
        }
    }
}
