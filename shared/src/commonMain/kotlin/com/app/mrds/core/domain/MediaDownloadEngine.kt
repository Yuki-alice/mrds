package com.app.mrds.core.domain

import com.app.mrds.core.model.ArchiveAssetKind

data class EngineDownloadRequest(
    val taskId: String,
    val postId: String,
    val mediaId: String,
    val kind: ArchiveAssetKind,
    val sourceUrl: String,
    val targetRelativePath: String,
    val targetManifestRelativePath: String?,
)

data class EngineDownloadResult(
    val relativePath: String,
    val manifestPath: String?,
    val bytes: Long,
    val sha256: String,
)

interface MediaDownloadEngine {
    suspend fun downloadAsset(
        request: EngineDownloadRequest,
        onProgress: suspend (bytesDownloaded: Long, totalBytes: Long?) -> Unit,
    ): EngineDownloadResult

    suspend fun pause(taskId: String)

    suspend fun cancel(taskId: String)

    suspend fun verifyVideoArchive(relativeDir: String): Boolean
}
