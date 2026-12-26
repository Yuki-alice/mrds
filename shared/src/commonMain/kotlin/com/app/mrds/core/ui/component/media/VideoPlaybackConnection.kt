package com.app.mrds.core.ui.component.media

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.app.mrds.core.media.configureMediaPlayerNetworkTimeout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.withContext
import org.openani.mediamp.MediaStatus
import org.openani.mediamp.MediampPlayer
import org.openani.mediamp.source.UriMediaData

/**
 * ExoPlayer's DefaultHttpDataSource reuses keep-alive sockets, which media CDNs reject with HTTP 400
 * on subsequent segment requests; sending `Connection: close` disables socket reuse for remote streams.
 * Desktop/iOS mpv also disables ffmpeg http_persistent via configureMediaPlayerNetworkTimeout.
 */
internal fun streamRequestHeaders(uri: String): Map<String, String> =
    if (uri.startsWith("https://", ignoreCase = true)) mapOf("Connection" to "close") else emptyMap()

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
    LaunchedEffect(player, uri, startPositionMs, reloadToken) {
        if (uri == null) {
            player.stopPlayback()
            return@LaunchedEffect
        }
        try {
            configureMediaPlayerNetworkTimeout(player)
            player.setMediaData(
                data = UriMediaData(uri = uri, headers = streamRequestHeaders(uri)),
                playWhenReady = true,
                startPositionMillis = startPositionMs,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // MediaStatus.Error 会从 player.state 暴露给界面并展示重试，无需在这里处理。
        }
    }

    if (uri != null) {
        // Bind callbacks to this media session's LaunchedEffect instead of rememberUpdatedState:
        // when uri changes or becomes null, composition swaps the callback reference before the
        // old effect's finally block runs, which would write the old position into the new mediaId.
        LaunchedEffect(player, uri) {
            // Track last observed values for this uri only: after playUri switches the shared player to the next
            // video, reading player.currentPositionMillis in finally can read the next video's reset position.
            var lastPositionMs = player.currentPositionMillis.value
            var lastPlaying = player.state.value.playWhenReady
            var lastStatus: MediaStatus = player.state.value.mediaStatus
            try {
                combine(player.state, player.currentPositionMillis) { playerState, position ->
                    Triple(playerState.mediaStatus, playerState.playWhenReady, position)
                }
                    .onEach { sample ->
                        lastStatus = sample.first
                        lastPlaying = sample.second
                        lastPositionMs = sample.third
                    }
                    .distinctUntilChangedBy { sample ->
                        Triple(
                            sample.first,
                            sample.second,
                            if (sample.second) sample.third / 5_000L else sample.third,
                        )
                    }
                    .collect { sample ->
                        when (sample.first) {
                            MediaStatus.Ended -> onClearCheckpoint()
                            MediaStatus.Ready -> onCheckpoint(sample.third, sample.second)
                            else -> Unit
                        }
                    }
            } finally {
                withContext(NonCancellable) {
                    if (lastStatus is MediaStatus.Ready) {
                        onCheckpoint(lastPositionMs, lastPlaying)
                    }
                }
            }
        }
    }
}
