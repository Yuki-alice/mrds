package com.app.mrds.core.database

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.Query
import androidx.room3.Upsert

@Entity(tableName = "playback_progress", primaryKeys = ["postId", "mediaId"])
data class PlaybackProgress(
    val postId: String,
    val mediaId: String,
    val positionMs: Long,
    val playWhenReady: Boolean,
)

@Dao
interface PlaybackDao {
    @Query("SELECT * FROM playback_progress WHERE postId = :postId AND mediaId = :mediaId")
    suspend fun find(postId: String, mediaId: String): PlaybackProgress?

    @Upsert
    suspend fun save(progress: PlaybackProgress)

    @Query("DELETE FROM playback_progress WHERE postId = :postId AND mediaId = :mediaId")
    suspend fun clear(postId: String, mediaId: String)
}
