package com.app.mrds.core.ui.component.media

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.openani.mediamp.MediaStatus
import org.openani.mediamp.MediampPlayer
import org.openani.mediamp.PlaybackEvent
import org.openani.mediamp.PlaybackState
import org.openani.mediamp.PlayerState
import org.openani.mediamp.InternalForInheritanceMediampApi
import org.openani.mediamp.features.PlayerFeatures
import org.openani.mediamp.features.playerFeaturesOf
import org.openani.mediamp.metadata.MediaProperties
import org.openani.mediamp.source.MediaData
import org.openani.mediamp.source.MediaExtraFiles
import org.openani.mediamp.source.UriMediaData
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class)
class VideoPlaybackConnectionTest {

    @Test
    fun switchingUriSavesOldPositionToOldMediaCallback(): Unit = runBlocking {
        val player = FakeMediampPlayer()
        var activeMedia by mutableStateOf<String?>("v1")
        val v1Positions = mutableListOf<Long>()
        val v2Positions = mutableListOf<Long>()

        withContext(Dispatchers.Main) {
            val scene = ImageComposeScene(600, 400, coroutineContext = Dispatchers.Main) {
                // Capture the session mediaId per composition, just like DetailVideoPlaybackHost.
                val media = activeMedia
                val uri = media?.let { "https://example.test/$it.m3u8" }
                VideoPlaybackConnection(
                    player = player,
                    uri = uri,
                    startPositionMs = 0L,
                    reloadToken = 0,
                    onCheckpoint = { positionMs, _ ->
                        when (media) {
                            "v1" -> v1Positions.add(positionMs)
                            "v2" -> v2Positions.add(positionMs)
                            else -> Unit
                        }
                    },
                    onClearCheckpoint = {},
                )
            }
            try {
                var nanos = 0L
                suspend fun pump(frames: Int) {
                    repeat(frames) {
                        nanos += 50_000_000L
                        scene.render(nanos).close()
                        delay(50)
                    }
                }

                pump(10)
                player.seekTo(4321L)
                pump(3)
                v1Positions.clear()
                v2Positions.clear()

                activeMedia = "v2"
                pump(12)

                assertTrue(
                    4321L in v1Positions,
                    "Old video's final position 4321 should be saved via v1's own onCheckpoint, got v1=$v1Positions v2=$v2Positions",
                )
                assertFalse(
                    4321L in v2Positions,
                    "Old video's position 4321 must not leak into v2's checkpoint, got v2=$v2Positions",
                )
            } finally {
                scene.close()
            }
        }
    }

    @Test
    fun closingSessionSavesLastPositionToPreviousMediaCallback(): Unit = runBlocking {
        val player = FakeMediampPlayer()
        var activeMedia by mutableStateOf<String?>("v1")
        val v1Positions = mutableListOf<Long>()

        withContext(Dispatchers.Main) {
            val scene = ImageComposeScene(600, 400, coroutineContext = Dispatchers.Main) {
                val media = activeMedia
                VideoPlaybackConnection(
                    player = player,
                    uri = media?.let { "https://example.test/$it.m3u8" },
                    startPositionMs = 0L,
                    reloadToken = 0,
                    // Mirrors DetailVideoPlaybackHost's no-op callback when session == null.
                    onCheckpoint = if (media == "v1") {
                        { positionMs, _ -> v1Positions.add(positionMs) }
                    } else {
                        { _, _ -> }
                    },
                    onClearCheckpoint = {},
                )
            }
            try {
                var nanos = 0L
                suspend fun pump(frames: Int) {
                    repeat(frames) {
                        nanos += 50_000_000L
                        scene.render(nanos).close()
                        delay(50)
                    }
                }

                pump(10)
                player.seekTo(5678L)
                pump(3)
                v1Positions.clear()

                activeMedia = null
                pump(12)

                assertTrue(
                    5678L in v1Positions,
                    "Closing session should still persist v1's last position 5678, got $v1Positions",
                )
            } finally {
                scene.close()
            }
        }
    }

    @OptIn(InternalForInheritanceMediampApi::class)
    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    private class FakeMediampPlayer : MediampPlayer {
        private val mutableState = MutableStateFlow<PlayerState>(PlayerState(MediaStatus.Ready, true, false))
        override val state: StateFlow<PlayerState> = mutableState

        private val mutablePosition = MutableStateFlow(0L)
        override val currentPositionMillis: StateFlow<Long> = mutablePosition

        private val mutableMediaData = MutableStateFlow<MediaData>(
            UriMediaData("https://example.test/initial.m3u8", emptyMap(), MediaExtraFiles()),
        )
        override val mediaData: StateFlow<MediaData> = mutableMediaData

        override val mediaProperties: StateFlow<MediaProperties> = MutableStateFlow(MediaProperties())
        override val events: SharedFlow<PlaybackEvent> = MutableSharedFlow()
        override val playbackProgress: Flow<Float> = flowOf(0f)
        override val features: PlayerFeatures = playerFeaturesOf()
        override val mainDispatcher: CoroutineDispatcher = Dispatchers.Main
        override val impl: Any = Any()
        override val playbackState: StateFlow<PlaybackState> = MutableStateFlow(PlaybackState.READY)

        val playedUris = mutableListOf<String>()
        var stopCount: Int = 0

        override suspend fun setMediaData(
            data: MediaData,
            playWhenReady: Boolean,
            startPositionMillis: Long,
        ) {
            val uri = (data as? org.openani.mediamp.source.UriMediaData)?.uri.orEmpty()
            playedUris.add(uri)
            mutableMediaData.value = data
            mutablePosition.value = startPositionMillis
            mutableState.value = PlayerState(MediaStatus.Ready, playWhenReady, false)
        }

        override fun play() {
            mutableState.value = mutableState.value.copy(playWhenReady = true)
        }

        override fun pause() {
            mutableState.value = mutableState.value.copy(playWhenReady = false)
        }

        override fun stopPlayback() {
            stopCount++
        }

        override fun seekTo(positionMillis: Long) {
            mutablePosition.value = positionMillis
        }

        override fun close() = Unit
    }
}
