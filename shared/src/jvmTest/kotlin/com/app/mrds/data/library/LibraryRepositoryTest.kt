package com.app.mrds.data.library

import androidx.room3.Room
import com.app.mrds.core.database.MrdsDatabase
import com.app.mrds.core.database.createMrdsDatabase
import com.app.mrds.core.model.PlaybackCheckpoint
import com.app.mrds.core.model.PostSummary
import com.app.mrds.core.model.ReadingAnchor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class LibraryRepositoryTest {
    private val samplePost = PostSummary(
        id = "8316",
        url = "https://mrds.com/archives/8316/",
        title = "阅读列表样本",
        author = "Tester",
        publishedAt = null,
        publishedLabel = null,
        categories = listOf("精选", "技术"),
        coverUrl = "https://pic.tukqxb.cn/cover.jpg",
        hot = true,
    )

    @Test
    fun favoritesWatchLaterHistoryAnchorsAndPlaybackPersistIndependently(): Unit = runBlocking {
        val dir = createTempDirectory("mrds-library-test").toFile()
        val dbPath = dir.resolve("library.db").absolutePath
        var nowMillis = 1_000_000L
        val testClock = object : Clock {
            override fun now(): Instant = Instant.fromEpochMilliseconds(nowMillis)
        }

        val db1 = createMrdsDatabase(Room.databaseBuilder<MrdsDatabase>(dbPath))
        try {
            val repo1 = DefaultLibraryRepository(db1.library(), db1.playback(), testClock)
            assertTrue(repo1.toggleFavorite(samplePost))
            nowMillis += 1_000L
            assertTrue(repo1.toggleWatchLater(samplePost))
            nowMillis += 1_000L
            repo1.recordHistory(samplePost)

            val state = repo1.getLibraryPostStream("8316").first()
            assertNotNull(state)
            assertTrue(state.isFavorite && state.isWatchLater && state.hasHistory)

            repo1.saveReadingAnchor(ReadingAnchor("8316", "block-4", 1.5f, testClock.now()))
            repo1.savePlaybackCheckpoint(PlaybackCheckpoint("8316", "vid-0", 12_345L, true))
        } finally {
            db1.close()
        }

        val db2 = createMrdsDatabase(Room.databaseBuilder<MrdsDatabase>(dbPath))
        try {
            val repo2 = DefaultLibraryRepository(db2.library(), db2.playback(), testClock)
            assertEquals(1, repo2.getFavoritesStream().first().size)
            assertEquals(1, repo2.getWatchLaterStream().first().size)
            assertEquals(1, repo2.getHistoryStream().first().size)

            // Offset fraction is clamped to 0..1 cleanly.
            val anchor = repo2.getReadingAnchor("8316")
            assertNotNull(anchor)
            assertEquals("block-4", anchor.blockId)
            assertEquals(1.0f, anchor.offsetFraction)
            assertEquals(PlaybackCheckpoint("8316", "vid-0", 12_345L, true), repo2.getPlaybackCheckpoint("8316", "vid-0"))

            // Clearing history leaves favorite & watch-later untouched.
            repo2.clearHistory()
            val afterHistoryClear = repo2.getLibraryPostStream("8316").first()
            assertNotNull(afterHistoryClear)
            assertFalse(afterHistoryClear.hasHistory)
            assertTrue(afterHistoryClear.isFavorite && afterHistoryClear.isWatchLater)

            assertFalse(repo2.toggleFavorite(samplePost))
            assertFalse(repo2.toggleWatchLater(samplePost))
            assertNull(repo2.getLibraryPostStream("8316").first())
        } finally {
            db2.close()
            dir.deleteRecursively()
        }
    }
}
