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
import kotlin.test.assertTrue

class DatabaseV4MigrationTest {
    @Test
    fun v3ToV4UpgradePreservesArchivesAndEnablesAppSettings(): Unit = runBlocking {
        val dir = createTempDirectory("mrds-v3-v4").toFile()
        val path = dir.resolve("v3.db").absolutePath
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
                connection.execSQL(
                    "CREATE TABLE library_post (postId TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, author TEXT, " +
                        "coverUrl TEXT, categoriesText TEXT, favoriteAtEpochMillis INTEGER, " +
                        "watchLaterAtEpochMillis INTEGER, lastOpenedAtEpochMillis INTEGER, updatedAtEpochMillis INTEGER NOT NULL)",
                )
                connection.execSQL("CREATE INDEX index_library_post_favoriteAtEpochMillis ON library_post (favoriteAtEpochMillis)")
                connection.execSQL("CREATE INDEX index_library_post_watchLaterAtEpochMillis ON library_post (watchLaterAtEpochMillis)")
                connection.execSQL("CREATE INDEX index_library_post_lastOpenedAtEpochMillis ON library_post (lastOpenedAtEpochMillis)")
                connection.execSQL(
                    "CREATE TABLE reading_anchor (postId TEXT NOT NULL PRIMARY KEY, blockId TEXT NOT NULL, " +
                        "offsetFraction REAL NOT NULL, updatedAtEpochMillis INTEGER NOT NULL)",
                )
                connection.execSQL(
                    "CREATE TABLE download_task (taskId TEXT NOT NULL PRIMARY KEY, parentTaskId TEXT, postId TEXT NOT NULL, " +
                        "mediaId TEXT, kind TEXT NOT NULL, title TEXT NOT NULL, sourceUrl TEXT, relativePath TEXT, " +
                        "state TEXT NOT NULL, bytesDownloaded INTEGER NOT NULL, totalBytes INTEGER, stopReason INTEGER NOT NULL, " +
                        "failureReason TEXT, createdAtEpochMillis INTEGER NOT NULL, updatedAtEpochMillis INTEGER NOT NULL)",
                )
                connection.execSQL("CREATE INDEX index_download_task_postId ON download_task (postId)")
                connection.execSQL("CREATE INDEX index_download_task_parentTaskId ON download_task (parentTaskId)")
                connection.execSQL("CREATE INDEX index_download_task_state ON download_task (state)")
                connection.execSQL("CREATE INDEX index_download_task_postId_mediaId ON download_task (postId, mediaId)")
                connection.execSQL(
                    "CREATE TABLE offline_archive (postId TEXT NOT NULL PRIMARY KEY, schemaVersion INTEGER NOT NULL, " +
                        "manifestPath TEXT NOT NULL, integrityStatus TEXT NOT NULL, totalBytes INTEGER NOT NULL, " +
                        "imageCount INTEGER NOT NULL, videoCount INTEGER NOT NULL, title TEXT NOT NULL, author TEXT, " +
                        "tagsText TEXT NOT NULL, bodyText TEXT NOT NULL, searchTokens TEXT NOT NULL, " +
                        "archivedAtEpochMillis INTEGER NOT NULL, updatedAtEpochMillis INTEGER NOT NULL)",
                )
                connection.execSQL("CREATE INDEX index_offline_archive_integrityStatus ON offline_archive (integrityStatus)")
                connection.execSQL("CREATE INDEX index_offline_archive_archivedAtEpochMillis ON offline_archive (archivedAtEpochMillis)")
                connection.execSQL(
                    "CREATE VIRTUAL TABLE offline_archive_fts USING FTS4(" +
                        "`title` TEXT NOT NULL, `tagsText` TEXT NOT NULL, `searchTokens` TEXT NOT NULL, content=`offline_archive`)",
                )
                connection.execSQL("CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_offline_archive_fts_BEFORE_UPDATE BEFORE UPDATE ON offline_archive BEGIN DELETE FROM offline_archive_fts WHERE docid=OLD.rowid; END")
                connection.execSQL("CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_offline_archive_fts_BEFORE_DELETE BEFORE DELETE ON offline_archive BEGIN DELETE FROM offline_archive_fts WHERE docid=OLD.rowid; END")
                connection.execSQL("CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_offline_archive_fts_AFTER_UPDATE AFTER UPDATE ON offline_archive BEGIN INSERT INTO offline_archive_fts(docid, title, tagsText, searchTokens) VALUES (NEW.rowid, NEW.title, NEW.tagsText, NEW.searchTokens); END")
                connection.execSQL("CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_offline_archive_fts_AFTER_INSERT AFTER INSERT ON offline_archive BEGIN INSERT INTO offline_archive_fts(docid, title, tagsText, searchTokens) VALUES (NEW.rowid, NEW.title, NEW.tagsText, NEW.searchTokens); END")
                connection.execSQL(
                    "INSERT INTO offline_archive VALUES ('8316', 1, '8316/post.json', 'COMPLETE', 4096, 1, 1, " +
                        "'离线迁移样本', 'Author', '新闻', '正文内容', '8316 离线 迁移 样本', 1000, 1000)",
                )
                connection.execSQL("INSERT INTO offline_archive_fts(offline_archive_fts) VALUES ('rebuild')")
                connection.execSQL("PRAGMA user_version = 3")
            }

            val db = createMrdsDatabase(Room.databaseBuilder<MrdsDatabase>(path))
            try {
                val archive = db.offlineArchives().findByPostId("8316")
                assertNotNull(archive)
                assertTrue(archive.isFullPost)
                assertEquals(listOf("8316"), db.offlineArchives().searchByFts("离线").first().map { it.postId })

                db.appSettings().upsert(AppSettingEntity("prefs", "{\"amoledBlack\":true}"))
                assertEquals("{\"amoledBlack\":true}", db.appSettings().find("prefs")?.value)
            } finally {
                db.close()
            }
        } finally {
            dir.deleteRecursively()
        }
    }
}
