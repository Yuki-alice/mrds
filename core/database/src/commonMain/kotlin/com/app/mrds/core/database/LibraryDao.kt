package com.app.mrds.core.database

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "library_post",
    indices = [
        Index("favoriteAtEpochMillis"),
        Index("watchLaterAtEpochMillis"),
        Index("lastOpenedAtEpochMillis"),
    ],
)
data class LibraryPostEntity(
    @PrimaryKey val postId: String,
    val title: String,
    val author: String?,
    val coverUrl: String?,
    val categoriesText: String?,
    val favoriteAtEpochMillis: Long?,
    val watchLaterAtEpochMillis: Long?,
    val lastOpenedAtEpochMillis: Long?,
    val updatedAtEpochMillis: Long,
)

@Entity(tableName = "reading_anchor")
data class ReadingAnchorEntity(
    @PrimaryKey val postId: String,
    val blockId: String,
    val offsetFraction: Float,
    val updatedAtEpochMillis: Long,
)

@Dao
interface LibraryDao {
    @Query("SELECT * FROM library_post WHERE favoriteAtEpochMillis IS NOT NULL ORDER BY favoriteAtEpochMillis DESC")
    fun observeFavorites(): Flow<List<LibraryPostEntity>>

    @Query("SELECT * FROM library_post WHERE watchLaterAtEpochMillis IS NOT NULL ORDER BY watchLaterAtEpochMillis DESC")
    fun observeWatchLater(): Flow<List<LibraryPostEntity>>

    @Query("SELECT * FROM library_post WHERE lastOpenedAtEpochMillis IS NOT NULL ORDER BY lastOpenedAtEpochMillis DESC")
    fun observeHistory(): Flow<List<LibraryPostEntity>>

    @Query("SELECT * FROM library_post WHERE postId = :postId")
    fun observeLibraryPost(postId: String): Flow<LibraryPostEntity?>

    @Query("SELECT * FROM library_post WHERE postId = :postId")
    suspend fun findLibraryPost(postId: String): LibraryPostEntity?

    @Upsert
    suspend fun upsertLibraryPost(entry: LibraryPostEntity)

    @Query("DELETE FROM library_post WHERE postId = :postId")
    suspend fun deleteLibraryPost(postId: String)

    @Query("UPDATE library_post SET lastOpenedAtEpochMillis = NULL, updatedAtEpochMillis = :updatedAtEpochMillis WHERE postId = :postId")
    suspend fun clearHistoryTimestamp(postId: String, updatedAtEpochMillis: Long)

    @Query("UPDATE library_post SET lastOpenedAtEpochMillis = NULL, updatedAtEpochMillis = :updatedAtEpochMillis WHERE lastOpenedAtEpochMillis IS NOT NULL")
    suspend fun clearAllHistoryTimestamps(updatedAtEpochMillis: Long)

    @Query("DELETE FROM library_post WHERE favoriteAtEpochMillis IS NULL AND watchLaterAtEpochMillis IS NULL AND lastOpenedAtEpochMillis IS NULL")
    suspend fun pruneEmptyLibraryPosts()

    @Transaction
    suspend fun clearHistoryAndPrune(postId: String, updatedAtEpochMillis: Long) {
        clearHistoryTimestamp(postId, updatedAtEpochMillis)
        pruneEmptyLibraryPosts()
    }

    @Transaction
    suspend fun clearAllHistoryAndPrune(updatedAtEpochMillis: Long) {
        clearAllHistoryTimestamps(updatedAtEpochMillis)
        pruneEmptyLibraryPosts()
    }

    @Query("SELECT * FROM reading_anchor WHERE postId = :postId")
    fun observeReadingAnchor(postId: String): Flow<ReadingAnchorEntity?>

    @Query("SELECT * FROM reading_anchor WHERE postId = :postId")
    suspend fun findReadingAnchor(postId: String): ReadingAnchorEntity?

    @Upsert
    suspend fun upsertReadingAnchor(anchor: ReadingAnchorEntity)

    @Query("DELETE FROM reading_anchor WHERE postId = :postId")
    suspend fun deleteReadingAnchor(postId: String)
}
