package com.app.mrds.core.database

import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.Fts4
import androidx.room3.Index
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "offline_archive",
    indices = [
        Index("integrityStatus"),
        Index("archivedAtEpochMillis"),
    ],
)
data class OfflineArchiveEntity(
    @PrimaryKey val postId: String,
    val schemaVersion: Int,
    val manifestPath: String,
    val integrityStatus: String,
    val totalBytes: Long,
    val imageCount: Int,
    val videoCount: Int,
    val title: String,
    val author: String?,
    val tagsText: String,
    val bodyText: String,
    val searchTokens: String,
    val archivedAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
    @ColumnInfo(defaultValue = "1") val isFullPost: Boolean = true,
)

@Fts4(contentEntity = OfflineArchiveEntity::class)
@Entity(tableName = "offline_archive_fts")
data class OfflineArchiveFtsEntity(
    val title: String,
    val tagsText: String,
    val searchTokens: String,
)

@Dao
interface OfflineArchiveDao {
    @Query("SELECT * FROM offline_archive ORDER BY archivedAtEpochMillis DESC")
    fun observeAll(): Flow<List<OfflineArchiveEntity>>

    @Query("SELECT * FROM offline_archive WHERE postId = :postId")
    fun observeByPostId(postId: String): Flow<OfflineArchiveEntity?>

    @Query("SELECT * FROM offline_archive WHERE postId = :postId")
    suspend fun findByPostId(postId: String): OfflineArchiveEntity?

    @Query("SELECT * FROM offline_archive ORDER BY archivedAtEpochMillis DESC")
    suspend fun listAll(): List<OfflineArchiveEntity>

    @Upsert
    suspend fun upsert(archive: OfflineArchiveEntity)

    @Query("UPDATE offline_archive SET integrityStatus = :integrityStatus, updatedAtEpochMillis = :updatedAtEpochMillis WHERE postId = :postId")
    suspend fun updateIntegrity(postId: String, integrityStatus: String, updatedAtEpochMillis: Long)

    @Query("DELETE FROM offline_archive WHERE postId = :postId")
    suspend fun deleteByPostId(postId: String)

    @Query(
        "SELECT offline_archive.* FROM offline_archive " +
            "JOIN offline_archive_fts ON offline_archive.rowid = offline_archive_fts.rowid " +
            "WHERE offline_archive_fts MATCH :ftsQuery " +
            "ORDER BY offline_archive.archivedAtEpochMillis DESC",
    )
    fun searchByFts(ftsQuery: String): Flow<List<OfflineArchiveEntity>>
}
