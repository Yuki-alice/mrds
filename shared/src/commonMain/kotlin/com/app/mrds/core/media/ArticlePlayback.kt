package com.app.mrds.core.media

import coil3.PlatformContext
import com.app.mrds.core.database.PlaybackDao
import com.app.mrds.core.database.PlaybackProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.openani.mediamp.MediaStatus
import org.openani.mediamp.MediampPlayer
import org.openani.mediamp.playUri

/** One player per open article video. Only stable site IDs belong in the database. */
internal class ArticlePlayback(
    private val context: PlatformContext,
    private val progress: PlaybackDao,
    private val createPlayer: (PlatformContext) -> MediampPlayer = ::MediampPlayer,
) {
    suspend fun <T> withPlayer(
        postId: String,
        mediaId: String?,
        uri: String,
        configure: suspend (MediampPlayer) -> Unit = {},
        block: suspend (MediampPlayer) -> T,
    ): T = withContext(Dispatchers.Main) {
        require(postId.isNotBlank())
        val id = mediaId?.takeIf { it.isNotBlank() }
        val saved = id?.let { progress.find(postId, it) }
        createPlayer(context).use { player ->
            configure(player)
            player.playUri(uri, saved?.playWhenReady ?: false, saved?.positionMs ?: 0L)
            if (id == null) return@withContext block(player)

            suspend fun checkpoint() {
                val state = player.state.value
                when (state.mediaStatus) {
                    MediaStatus.Ended -> progress.clear(postId, id)
                    MediaStatus.Ready -> progress.save(
                        PlaybackProgress(postId, id, player.currentPositionMillis.value, state.playWhenReady)
                    )
                    else -> Unit // A failed open or lost connection must not erase an earlier checkpoint.
                }
            }

            val recorder = launch {
                combine(player.state, player.currentPositionMillis) { state, position ->
                    // While paused, persist even a small adjustment made by the scrubber.
                    val bucket = if (state.playWhenReady) position / 5_000 else position
                    Triple(state.mediaStatus, state.playWhenReady, bucket)
                }.distinctUntilChanged().collect { checkpoint() }
            }
            try {
                block(player)
            } finally {
                withContext(NonCancellable) {
                    recorder.cancelAndJoin()
                    checkpoint()
                }
            }
        }
    }
}
