package com.app.mrds.core.database

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.runBlocking
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals

class PlaybackMigrationTest {
    @Test
    fun upgradeKeepsExistingIndexAndEnablesPlayback() = runBlocking {
        val dir = createTempDirectory("mrds-upgrade").toFile()
        val path = dir.resolve("old.db").absolutePath
        try {
            BundledSQLiteDriver().open(path).use { connection ->
                // Version 1 schema, before playback_progress existed.
                connection.execSQL(
                    "CREATE TABLE post_index (postId TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, " +
                        "author TEXT, category TEXT, indexedAtEpochMillis INTEGER NOT NULL)"
                )
                connection.execSQL("INSERT INTO post_index VALUES ('post', 'title', NULL, NULL, 1)")
                connection.execSQL("PRAGMA user_version = 1")
            }
            val db = createMrdsDatabase(Room.databaseBuilder<MrdsDatabase>(path))
            try {
                assertEquals("title", db.postIndex().find("post")?.title)
                val position = PlaybackProgress("post", "video", 15_000, false)
                db.playback().save(position)
                assertEquals(position, db.playback().find("post", "video"))
            } finally {
                db.close()
            }
        } finally {
            dir.deleteRecursively()
        }
    }
}
