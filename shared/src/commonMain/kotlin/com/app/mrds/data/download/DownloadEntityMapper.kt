package com.app.mrds.data.download

import com.app.mrds.core.database.DownloadTaskEntity
import com.app.mrds.core.database.OfflineArchiveEntity
import com.app.mrds.core.model.ArchiveIntegrity
import com.app.mrds.core.model.DownloadKind
import com.app.mrds.core.model.DownloadState
import com.app.mrds.core.model.DownloadTask
import com.app.mrds.core.model.OfflineArchive
import kotlin.time.Instant

internal fun DownloadTaskEntity.toDomain(): DownloadTask = DownloadTask(
    taskId = taskId,
    parentTaskId = parentTaskId,
    postId = postId,
    mediaId = mediaId,
    kind = runCatching { DownloadKind.valueOf(kind) }.getOrDefault(DownloadKind.POST),
    title = title,
    sourceUrl = sourceUrl,
    relativePath = relativePath,
    state = runCatching { DownloadState.valueOf(state) }.getOrDefault(DownloadState.FAILED),
    bytesDownloaded = bytesDownloaded,
    totalBytes = totalBytes,
    stopReason = stopReason,
    failureReason = failureReason,
    createdAt = Instant.fromEpochMilliseconds(createdAtEpochMillis),
    updatedAt = Instant.fromEpochMilliseconds(updatedAtEpochMillis),
)

internal fun DownloadTask.toEntity(): DownloadTaskEntity = DownloadTaskEntity(
    taskId = taskId,
    parentTaskId = parentTaskId,
    postId = postId,
    mediaId = mediaId,
    kind = kind.name,
    title = title,
    sourceUrl = sourceUrl,
    relativePath = relativePath,
    state = state.name,
    bytesDownloaded = bytesDownloaded,
    totalBytes = totalBytes,
    stopReason = stopReason,
    failureReason = failureReason,
    createdAtEpochMillis = createdAt.toEpochMilliseconds(),
    updatedAtEpochMillis = updatedAt.toEpochMilliseconds(),
)

internal fun OfflineArchiveEntity.toDomain(): OfflineArchive = OfflineArchive(
    postId = postId,
    schemaVersion = schemaVersion,
    manifestPath = manifestPath,
    integrity = runCatching { ArchiveIntegrity.valueOf(integrityStatus) }.getOrDefault(ArchiveIntegrity.NEEDS_REPAIR),
    totalBytes = totalBytes,
    imageCount = imageCount,
    videoCount = videoCount,
    title = title,
    author = author,
    tags = tagsText.split('\n').mapNotNull { it.trim().ifBlank { null } },
    bodyText = bodyText,
    archivedAt = Instant.fromEpochMilliseconds(archivedAtEpochMillis),
    updatedAt = Instant.fromEpochMilliseconds(updatedAtEpochMillis),
    isFullPost = isFullPost,
)
