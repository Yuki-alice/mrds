package com.app.mrds.core.model

import kotlin.time.Instant

enum class DownloadKind {
    POST,
    IMAGE,
    VIDEO_HLS,
    VIDEO_MP4,
}

enum class DownloadState {
    QUEUED,
    RUNNING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED,
}

data class DownloadTask(
    val taskId: String,
    val parentTaskId: String?,
    val postId: String,
    val mediaId: String?,
    val kind: DownloadKind,
    val title: String,
    val sourceUrl: String?,
    val relativePath: String?,
    val state: DownloadState,
    val bytesDownloaded: Long,
    val totalBytes: Long?,
    val stopReason: Int,
    val failureReason: String?,
    val createdAt: Instant,
    val updatedAt: Instant,
)

enum class ArchiveIntegrity {
    COMPLETE,
    PARTIAL,
    NEEDS_REPAIR,
    MISSING,
}

enum class ArchiveAssetKind {
    IMAGE,
    VIDEO_HLS,
    VIDEO_MP4,
}

enum class ArchiveTypeFilter {
    ALL,
    POST,
    VIDEO,
    IMAGE,
}

data class ArchiveAsset(
    val mediaId: String,
    val legacyMediaId: String? = null,
    val legacyBlockId: String? = null,
    val kind: ArchiveAssetKind,
    val sourceUrl: String,
    val relativePath: String,
    val manifestPath: String?,
    val bytes: Long,
    val sha256: String,
)

data class OfflineArchive(
    val postId: String,
    val schemaVersion: Int,
    val manifestPath: String,
    val integrity: ArchiveIntegrity,
    val totalBytes: Long,
    val imageCount: Int,
    val videoCount: Int,
    val title: String,
    val author: String?,
    val tags: List<String>,
    val bodyText: String,
    val archivedAt: Instant,
    val updatedAt: Instant,
    val isFullPost: Boolean = true,
)

data class DownloadedMediaItem(
    val postId: String,
    val postTitle: String,
    val mediaId: String,
    val kind: ArchiveAssetKind,
    val relativePath: String,
    val manifestPath: String?,
    val bytes: Long,
    val archivedAt: Instant,
    val belongsToFullPost: Boolean,
)

data class OfflinePostContent(
    val post: PostDetail,
    val assets: Map<String, ArchiveAsset>,
    val archivedAt: Instant,
)

data class ReconciliationReport(
    val checkedCount: Int,
    val completeCount: Int,
    val partialPostIds: List<String>,
    val needsRepairPostIds: List<String>,
    val missingPostIds: List<String>,
)
