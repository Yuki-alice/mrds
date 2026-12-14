package com.app.mrds.core.domain

import com.app.mrds.core.model.ArchiveTypeFilter
import com.app.mrds.core.model.DownloadTask
import com.app.mrds.core.model.DownloadedMediaItem
import com.app.mrds.core.model.OfflineArchive
import com.app.mrds.core.model.OfflinePostContent
import com.app.mrds.core.model.PostDetail
import com.app.mrds.core.model.ReconciliationReport
import kotlinx.coroutines.flow.Flow

interface DownloadRepository {
    fun getTasksStream(): Flow<List<DownloadTask>>

    fun getPostTasksStream(postId: String): Flow<List<DownloadTask>>

    fun getArchivesStream(): Flow<List<OfflineArchive>>

    fun getArchiveStream(postId: String): Flow<OfflineArchive?>

    fun searchArchivesStream(query: String, filter: ArchiveTypeFilter = ArchiveTypeFilter.POST): Flow<List<OfflineArchive>>

    fun getDownloadedVideosStream(query: String = ""): Flow<List<DownloadedMediaItem>>

    fun getDownloadedImagesStream(query: String = ""): Flow<List<DownloadedMediaItem>>

    suspend fun enqueueImage(post: PostDetail, mediaId: String): DownloadTask

    suspend fun enqueueVideo(post: PostDetail, mediaId: String): DownloadTask

    suspend fun enqueueFullPost(post: PostDetail): DownloadTask

    suspend fun pauseTask(taskId: String)

    suspend fun resumeTask(taskId: String)

    suspend fun retryTask(taskId: String)

    suspend fun cancelTask(taskId: String)

    suspend fun removeTask(taskId: String)

    suspend fun pauseAll()

    suspend fun resumeAll()

    suspend fun deleteArchive(postId: String)

    suspend fun deleteMediaAsset(postId: String, mediaId: String)

    suspend fun loadOfflinePost(postId: String): OfflinePostContent?

    suspend fun reconcileArchives(): ReconciliationReport

    suspend fun repairAsset(postId: String, mediaId: String, freshSourceUrl: String? = null): OfflineArchive
}
