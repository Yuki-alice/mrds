package com.app.mrds.data.download

import com.app.mrds.core.domain.ArchiveFileSystem
import com.app.mrds.core.domain.EngineDownloadRequest
import com.app.mrds.core.domain.EngineDownloadResult
import com.app.mrds.core.domain.MediaDownloadEngine
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.media.VideoArchiveManifest
import com.app.mrds.core.model.ArchiveAssetKind

internal class IosMediaDownloadEngine(
    private val imageLoader: ArticleImageLoader,
    private val fileSystem: ArchiveFileSystem,
) : MediaDownloadEngine {
    override suspend fun downloadAsset(
        request: EngineDownloadRequest,
        onProgress: suspend (bytesDownloaded: Long, totalBytes: Long?) -> Unit,
    ): EngineDownloadResult = when (request.kind) {
        ArchiveAssetKind.IMAGE -> {
            val loaded = imageLoader.load(request.sourceUrl)
            val originalBytes = imageLoader.original(loaded)
            fileSystem.writeBytesAtomic(request.targetRelativePath, originalBytes)
            val size = originalBytes.size.toLong()
            val sha = requireNotNull(fileSystem.sha256Hex(request.targetRelativePath)) {
                "Failed to hash iOS image archive ${request.targetRelativePath}"
            }
            onProgress(size, size)
            EngineDownloadResult(
                relativePath = request.targetRelativePath,
                manifestPath = null,
                bytes = size,
                sha256 = sha,
            )
        }

        ArchiveAssetKind.VIDEO_HLS, ArchiveAssetKind.VIDEO_MP4 ->
            throw UnsupportedOperationException(
                "iOS offline video download requires macOS/Xcode AVAssetDownloadURLSession integration",
            )
    }

    override suspend fun pause(taskId: String) = Unit

    override suspend fun cancel(taskId: String) = Unit

    override suspend fun verifyVideoArchive(relativeDir: String): Boolean {
        val cleanDir = ArchiveRelativePaths.validate(relativeDir)
        val manifestText = fileSystem.readText("$cleanDir/manifest.json") ?: return false
        val manifest = runCatching {
            VideoArchiveManifest.decodeFromJson(manifestText).also { it.validateStructure() }
        }.getOrNull() ?: return false
        val playlistRel = "$cleanDir/${manifest.playlist.path}"
        if (fileSystem.fileSize(playlistRel) != manifest.playlist.bytes) return false
        if (fileSystem.sha256Hex(playlistRel) != manifest.playlist.sha256) return false
        for (segment in manifest.segments) {
            val segRel = "$cleanDir/${segment.path}"
            if (fileSystem.fileSize(segRel) != segment.bytes) return false
            if (fileSystem.sha256Hex(segRel) != segment.sha256) return false
        }
        return true
    }
}
