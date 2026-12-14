package com.app.mrds.core.database

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class DatabaseV3MigrationTest {
    @Test
    fun v1ToV3UpgradePreservesPostIndexAndEnablesFts(): Unit = runBlocking {
        val dir = createTempDirectory("mrds-v1-v3").toFile()
        val path = dir.resolve("v1.db").absolutePath
        try {
            BundledSQLiteDriver().open(path).use { connection ->
                connection.execSQL(
                    "CREATE TABLE post_index (postId TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, " +
                        "author TEXT, category TEXT, indexedAtEpochMillis INTEGER NOT NULL)",
                )
                connection.execSQL("INSERT INTO post_index VALUES ('8316', 'Legacy Post', 'Alice', 'News', 100)")
                connection.execSQL("PRAGMA user_version = 1")
            }

            val db = createMrdsDatabase(Room.databaseBuilder<MrdsDatabase>(path))
            try {
                assertEquals("Legacy Post", db.postIndex().find("8316")?.title)
                verifyV3TablesAndFts(db)
            } finally {
                db.close()
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun v2ToV3UpgradePreservesPostIndexAndPlayback(): Unit = runBlocking {
        val dir = createTempDirectory("mrds-v2-v3").toFile()
        val path = dir.resolve("v2.db").absolutePath
        try {
            BundledSQLiteDriver().open(path).use { connection ->
                connection.execSQL(
                    "CREATE TABLE post_index (postId TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, " +
                        "author TEXT, category TEXT, indexedAtEpochMillis INTEGER NOT NULL)",
                )
                connection.execSQL(
                    "CREATE TABLE playback_progress (postId TEXT NOT NULL, mediaId TEXT NOT NULL, " +
                        "positionMs INTEGER NOT NULL, playWhenReady INTEGER NOT NULL, PRIMARY KEY(postId, mediaId))",
                )
                connection.execSQL("INSERT INTO post_index VALUES ('46368', 'Tall Image', 'Bob', 'Guide', 200)")
                connection.execSQL("INSERT INTO playback_progress VALUES ('46368', 'vid-0', 42000, 1)")
                connection.execSQL("PRAGMA user_version = 2")
            }

            val db = createMrdsDatabase(Room.databaseBuilder<MrdsDatabase>(path))
            try {
                assertEquals("Tall Image", db.postIndex().find("46368")?.title)
                assertEquals(PlaybackProgress("46368", "vid-0", 42_000, true), db.playback().find("46368", "vid-0"))
                verifyV3TablesAndFts(db)
            } finally {
                db.close()
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    private suspend fun verifyV3TablesAndFts(db: MrdsDatabase) {
        val library = db.library()
        library.upsertLibraryPost(
            LibraryPostEntity(
                postId = "8316",
                title = "离线归档测试",
                author = "Author",
                coverUrl = null,
                categoriesText = "精选,技术",
                favoriteAtEpochMillis = 1_000L,
                watchLaterAtEpochMillis = null,
                lastOpenedAtEpochMillis = 2_000L,
                updatedAtEpochMillis = 2_000L,
            ),
        )
        assertEquals(1, library.observeFavorites().first().size)
        library.clearHistoryAndPrune("8316", 3_000L)
        assertNotNull(library.findLibraryPost("8316"))
        assertNull(library.findLibraryPost("8316")?.lastOpenedAtEpochMillis)

        val anchor = ReadingAnchorEntity("8316", "block-3", 0.45f, 3_500L)
        library.upsertReadingAnchor(anchor)
        assertEquals(anchor, library.findReadingAnchor("8316"))

        val downloads = db.downloads()
        downloads.upsert(
            DownloadTaskEntity(
                taskId = "post:8316",
                parentTaskId = null,
                postId = "8316",
                mediaId = null,
                kind = "POST",
                title = "离线归档测试",
                sourceUrl = null,
                relativePath = "8316/post.json",
                state = "COMPLETED",
                bytesDownloaded = 1024L,
                totalBytes = 1024L,
                stopReason = 0,
                failureReason = null,
                createdAtEpochMillis = 1_000L,
                updatedAtEpochMillis = 1_500L,
            ),
        )
        assertEquals("COMPLETED", downloads.findById("post:8316")?.state)

        val archives = db.offlineArchives()
        archives.upsert(
            OfflineArchiveEntity(
                postId = "8316",
                schemaVersion = 1,
                manifestPath = "8316/post.json",
                integrityStatus = "COMPLETE",
                totalBytes = 2048L,
                imageCount = 2,
                videoCount = 1,
                title = "离线归档测试",
                author = "Author",
                tagsText = "新闻 现场",
                bodyText = "正文包含关键内容",
                searchTokens = "8316 离线 归档 测试 离 线 归 档 测 试 新闻 现场",
                archivedAtEpochMillis = 4_000L,
                updatedAtEpochMillis = 4_000L,
            ),
        )
        val matched = archives.searchByFts("归档").first()
        assertEquals(listOf("8316"), matched.map { it.postId })

        archives.deleteByPostId("8316")
        assertEquals(emptyList(), archives.searchByFts("归档").first())
    }
}
