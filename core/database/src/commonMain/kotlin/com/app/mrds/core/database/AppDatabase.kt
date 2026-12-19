package com.app.mrds.core.database

import androidx.room3.AutoMigration
import androidx.room3.ConstructedBy
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor
import androidx.sqlite.driver.bundled.BundledSQLiteDriver

@Database(
    entities = [
        PostIndexEntry::class,
        PlaybackProgress::class,
        LibraryPostEntity::class,
        ReadingAnchorEntity::class,
        DownloadTaskEntity::class,
        OfflineArchiveEntity::class,
        OfflineArchiveFtsEntity::class,
        AppSettingEntity::class,
    ],
    version = 4,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
    ],
    exportSchema = true,
)
@ConstructedBy(AppDatabaseConstructor::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun postIndex(): PostIndexDao
    abstract fun playback(): PlaybackDao
    abstract fun library(): LibraryDao
    abstract fun downloads(): DownloadDao
    abstract fun offlineArchives(): OfflineArchiveDao
    abstract fun appSettings(): AppSettingsDao
}

@Suppress("KotlinNoActualForExpect")
expect object AppDatabaseConstructor : RoomDatabaseConstructor<AppDatabase> {
    override fun initialize(): AppDatabase
}

fun createAppDatabase(builder: RoomDatabase.Builder<AppDatabase>): AppDatabase =
    builder.setDriver(BundledSQLiteDriver()).build()
