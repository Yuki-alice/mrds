package com.app.mrds.core

import androidx.room3.Room
import coil3.PlatformContext
import com.app.mrds.core.database.MrdsDatabase
import com.app.mrds.core.database.createMrdsDatabase
import com.app.mrds.core.media.ArticlePlayback
import com.app.mrds.core.media.HlsPlaylist
import com.app.mrds.core.media.MediaStore
import com.app.mrds.core.network.FileOriginCache
import com.app.mrds.core.network.SiteDirectory
import com.app.mrds.core.network.origin
import com.app.mrds.core.parser.ContentBlock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.openani.mediamp.MediaStatus
import org.openani.mediamp.MediampPlayer
import org.openani.mediamp.features.AudioLevelController
import org.openani.mediamp.features.Screenshots
import org.openani.mediamp.mpv.MPVHandle
import org.openani.mediamp.mpv.MpvMediampPlayer
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO
import javax.swing.Timer
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.TimeSource

/** Opt-in only. Never print a media URI or use the production database. */
class LivePlaybackTest {
    private val root = Files.createDirectories(Path.of(System.getProperty("mrds.playbackDir")))
    private val dir = Files.createTempDirectory(root, "video-")
    private suspend fun <T> withDatabase(block: suspend (MrdsDatabase) -> T): T {
        val db = createMrdsDatabase(Room.databaseBuilder<MrdsDatabase>(dir.resolve("test.db").toString()))
        try {
            return block(db)
        } finally {
            db.close()
        }
    }

    private fun record(line: String) {
        Files.writeString(dir.resolve("metrics.txt"), "$line\n",
            java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND)
        println(line)
    }

    private val MediampPlayer.nativeMs: Long
        get() = ((impl as MPVHandle).getPropertyDoubleOrNull("time-pos")?.times(1000))?.toLong() ?: -1L

    // MediaMP publishes an optimistic position on seek. Require mpv's decoded clock as well.
    private suspend fun MediampPlayer.awaitClock(range: LongRange): Long = withTimeout(30_000) {
        while (nativeMs !in range || currentPositionMillis.value !in range || state.value.isBuffering) {
            check(state.value.mediaStatus == MediaStatus.Ready) { "Player left Ready before reaching $range" }
            delay(50)
        }
        nativeMs
    }

    private fun headless(player: MediampPlayer) {
        player.features.getOrFail(AudioLevelController).setMute(true)
        check((player as MpvMediampPlayer).createRenderContext())
    }

    private suspend fun MediampPlayer.frame(name: String) {
        val file = dir.resolve("$name.png")
        features.getOrFail(Screenshots).takeScreenshot(file.toString())
        val frame = ImageIO.read(file.toFile())
        assertEquals(852, frame.width)
        assertEquals(480, frame.height)
    }

    @Test
    fun streamSeekPauseAndReplayLocalHls() = runBlocking {
        // With no displayable window, AWT can retire the event thread while a network open
        // is pending. MediaMP binds each player to one thread for its entire lifetime.
        val keepAlive = Timer(200) {}.apply { start() }
        try {
            verifyPlayback()
        } finally {
            keepAlive.stop()
        }
    }

    private suspend fun verifyPlayback() {
        val post = SiteDirectory(FileOriginCache(root.resolve("last-origin"))).use { it.article("8316").post }
        require("火箭" in post.title)
        val video = post.blocks.filterIsInstance<ContentBlock.Video>().single()
        val id = requireNotNull(video.id)
        val source = video.sources.first { it.quality == "h264" && it.type == "hls" }
        val store = MediaStore(newsMediaOrigins.map(::URI).toSet())
        val uri = URI(source.url)
        val vod = store.playlist(uri) as HlsPlaylist.Vod
        for (segment in vod.segments) {
            require(uri.resolve(segment.uri).origin() in newsMediaOrigins)
            segment.key?.let { require(uri.resolve(it.uri).origin() in newsMediaOrigins) }
        }
        record("post=${post.id} segments=${vod.segments.size}")
        val saved = withDatabase { db ->
            val player = ArticlePlayback(PlatformContext.INSTANCE, db.playback())
            val start = TimeSource.Monotonic.markNow()
            withTimeout(90_000) {
                player.withPlayer(post.id, id, source.url, ::headless) { p ->
                    p.play()
                    val playing = p.awaitClock(300L..8_000L)
                    record("onlineMs=$playing elapsedMs=${start.elapsedNow().inWholeMilliseconds}")
                    p.frame("online")
                    p.seekTo(30_000)
                    val forward = p.awaitClock(30_300L..33_000L)
                    p.pause()
                    delay(300)
                    val stopped = p.nativeMs
                    assertTrue(stopped in 30_000L..34_000L)
                    delay(1000)
                    val drift = abs(p.nativeMs - stopped)
                    assertFalse(p.state.value.playWhenReady)
                    assertTrue(drift <= 80)
                    record("forwardMs=$forward pauseMs=$stopped driftMs=$drift")
                    p.frame("forward")
                    assertTrue(Files.mismatch(dir.resolve("online.png"), dir.resolve("forward.png")) != -1L)
                    p.play()
                    val resumed = p.awaitClock(stopped + 1000..stopped + 4_000)
                    p.pause()
                    p.seekTo(15_000)
                    val back = p.awaitClock(14_750L..15_250L)
                    assertFalse(p.state.value.playWhenReady)
                    record("resumeMs=$resumed backwardPausedMs=$back")
                    withTimeout(5_000) {
                        while ((db.playback().find(post.id, id)?.positionMs ?: -1L) !in 14_750L..15_250L) delay(50)
                    }
                }
            }
            requireNotNull(db.playback().find(post.id, id)).also {
                assertFalse(it.playWhenReady)
                record("savedMs=${it.positionMs}")
            }
        }
        val index = store.video(source, dir.resolve("offline"))
        // Exact match excludes remote segments, keys, redirects and extra HLS tags.
        assertEquals(vod.localIndex(), Files.readString(index))
        withDatabase { db ->
            assertEquals(saved, db.playback().find(post.id, id))
            val player = ArticlePlayback(PlatformContext.INSTANCE, db.playback())
            withTimeout(90_000) {
                player.withPlayer(post.id, id, index.toUri().toString(), configure = { player ->
                    headless(player)
                    check((player.impl as MPVHandle).setPropertyString("demuxer-lavf-o", "protocol_whitelist=file"))
                }) { p ->
                    assertFalse(p.state.value.playWhenReady)
                    val restored = p.awaitClock(saved.positionMs - 250..saved.positionMs + 250)
                    assertEquals(false, (p.impl as MPVHandle).getPropertyBooleanOrNull("demuxer-via-network"))
                    record("offlineRestoredMs=$restored")
                    p.seekTo(0)
                    p.play()
                    val replay = p.awaitClock(350L..3_000L)
                    p.frame("offline")
                    record("offlineReplayMs=$replay")
                    // The active session must checkpoint without a pause or an explicit close.
                    withTimeout(12_000) {
                        while (true) {
                            val row = db.playback().find(post.id, id)
                            if (row != null && row.playWhenReady && row.positionMs in 5_000L..12_000L) {
                                record("periodicMs=${row.positionMs}")
                                break
                            }
                            delay(100)
                        }
                    }
                    val end = p.state.first { it.mediaStatus != MediaStatus.Ready }
                    assertEquals(MediaStatus.Ended, end.mediaStatus)
                    val endMs = p.currentPositionMillis.value
                    assertTrue(abs(endMs - vod.segments.sumOf { it.duration } * 1000) < 250)
                    record("offlineEndMs=$endMs")
                }
            }
            assertNull(db.playback().find(post.id, id))
        }
        record("completed=true")
    }
}
