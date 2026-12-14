package com.app.mrds.core.database

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "download_task",
    indices = [
        Index("postId"),
        Index("parentTaskId"),
        Index("state"),
        Index(value = ["postId", "mediaId"]),
    ],
)
data class DownloadTaskEntity(
    @PrimaryKey val taskId: String,
    val parentTaskId: String?,
    val postId: String,
    val mediaId: String?,
    val kind: String,
    val title: String,
    val sourceUrl: String?,
    val relativePath: String?,
    val state: String,
    val bytesDownloaded: Long,
    val totalBytes: Long?,
    val stopReason: Int,
    val failureReason: String?,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
)

@Dao
interface DownloadDao {
    @Query("SELECT * FROM download_task ORDER BY updatedAtEpochMillis DESC, createdAtEpochMillis DESC")
    fun observeAll(): Flow<List<DownloadTaskEntity>>

    @Query("SELECT * FROM download_task ORDER BY updatedAtEpochMillis DESC, createdAtEpochMillis DESC")
    suspend fun listAll(): List<DownloadTaskEntity>

    @Query("SELECT * FROM download_task WHERE postId = :postId ORDER BY createdAtEpochMillis ASC")
    fun observeByPost(postId: String): Flow<List<DownloadTaskEntity>>

    @Query("SELECT * FROM download_task WHERE taskId = :taskId")
    suspend fun findById(taskId: String): DownloadTaskEntity?

    @Query("SELECT * FROM download_task WHERE postId = :postId ORDER BY createdAtEpochMillis ASC")
    suspend fun findByPost(postId: String): List<DownloadTaskEntity>

    @Query("SELECT * FROM download_task WHERE parentTaskId = :parentTaskId ORDER BY createdAtEpochMillis ASC")
    suspend fun findByParent(parentTaskId: String): List<DownloadTaskEntity>

    @Query("SELECT * FROM download_task WHERE postId = :postId AND mediaId = :mediaId")
    suspend fun findByPostAndMedia(postId: String, mediaId: String): DownloadTaskEntity?

    @Upsert
    suspend fun upsert(task: DownloadTaskEntity)

    @Upsert
    suspend fun upsertAll(tasks: List<DownloadTaskEntity>)

    @Query("UPDATE download_task SET bytesDownloaded = :bytesDownloaded, totalBytes = :totalBytes, updatedAtEpochMillis = :updatedAtEpochMillis WHERE taskId = :taskId")
    suspend fun updateProgress(taskId: String, bytesDownloaded: Long, totalBytes: Long?, updatedAtEpochMillis: Long)

    @Query("UPDATE download_task SET state = :state, stopReason = :stopReason, failureReason = :failureReason, updatedAtEpochMillis = :updatedAtEpochMillis WHERE taskId = :taskId")
    suspend fun updateState(taskId: String, state: String, stopReason: Int, failureReason: String?, updatedAtEpochMillis: Long)

    @Query("DELETE FROM download_task WHERE taskId = :taskId")
    suspend fun deleteById(taskId: String)

    @Query("DELETE FROM download_task WHERE postId = :postId")
    suspend fun deleteByPost(postId: String)
}
