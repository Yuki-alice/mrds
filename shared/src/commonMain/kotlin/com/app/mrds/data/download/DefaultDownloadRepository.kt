package com.app.mrds.data.download

import com.app.mrds.core.domain.DownloadRepository
import com.app.mrds.core.model.ArchiveTypeFilter
import com.app.mrds.core.model.DownloadTask
import com.app.mrds.core.model.DownloadedMediaItem
import com.app.mrds.core.model.OfflineArchive
import com.app.mrds.core.model.OfflinePostContent
import com.app.mrds.core.model.PostDetail
import com.app.mrds.core.model.ReconciliationReport
import kotlinx.coroutines.flow.Flow

internal class DefaultDownloadRepository(
    private val coordinator: DownloadCoordinator,
) : DownloadRepository {
    override fun getTasksStream(): Flow<List<DownloadTask>> = coordinator.observeTasks()

    override fun getPostTasksStream(postId: String): Flow<List<DownloadTask>> = coordinator.observePostTasks(postId)

    override fun getArchivesStream(): Flow<List<OfflineArchive>> = coordinator.observeArchives()

    override fun getArchiveStream(postId: String): Flow<OfflineArchive?> = coordinator.observeArchive(postId)

    override fun searchArchivesStream(query: String, filter: ArchiveTypeFilter): Flow<List<OfflineArchive>> =
        coordinator.searchArchives(query, filter)

    override fun getDownloadedVideosStream(query: String): Flow<List<DownloadedMediaItem>> =
        coordinator.observeDownloadedMedia(query = query, wantVideos = true)

    override fun getDownloadedImagesStream(query: String): Flow<List<DownloadedMediaItem>> =
        coordinator.observeDownloadedMedia(query = query, wantVideos = false)

    override suspend fun enqueueImage(post: PostDetail, mediaId: String): DownloadTask =
        coordinator.enqueueImage(post, mediaId)

    override suspend fun enqueueVideo(post: PostDetail, mediaId: String): DownloadTask =
        coordinator.enqueueVideo(post, mediaId)

    override suspend fun enqueueFullPost(post: PostDetail): DownloadTask =
        coordinator.enqueueFullPost(post)

    override suspend fun pauseTask(taskId: String) = coordinator.pauseTask(taskId)

    override suspend fun resumeTask(taskId: String) = coordinator.resumeTask(taskId)

    override suspend fun retryTask(taskId: String) = coordinator.retryTask(taskId)

    override suspend fun cancelTask(taskId: String) = coordinator.cancelTask(taskId)

    override suspend fun removeTask(taskId: String) = coordinator.removeTask(taskId)

    override suspend fun pauseAll() = coordinator.pauseAll()

    override suspend fun resumeAll() = coordinator.resumeAll()

    override suspend fun deleteArchive(postId: String) = coordinator.deleteArchive(postId)

    override suspend fun deleteMediaAsset(postId: String, mediaId: String) =
        coordinator.deleteMediaAsset(postId, mediaId)

    override suspend fun loadOfflinePost(postId: String): OfflinePostContent? =
        coordinator.loadOfflinePost(postId)

    override suspend fun reconcileArchives(): ReconciliationReport =
        coordinator.reconcileArchives()

    override suspend fun repairAsset(
        postId: String,
        mediaId: String,
        freshSourceUrl: String?,
    ): OfflineArchive = coordinator.repairAsset(postId, mediaId, freshSourceUrl)
}
