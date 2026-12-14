package com.app.mrds.data.download

import com.app.mrds.core.domain.ArchiveFileSystem
import com.app.mrds.core.domain.EngineDownloadRequest
import com.app.mrds.core.domain.EngineDownloadResult
import com.app.mrds.core.domain.MediaDownloadEngine
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.media.MediaStore
import com.app.mrds.core.media.VideoArchiveManifest
import com.app.mrds.core.model.ArchiveAssetKind
import com.app.mrds.core.parser.VideoSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path

internal class JvmMediaDownloadEngine(
    private val imageLoader: ArticleImageLoader,
    private val fileSystem: ArchiveFileSystem,
    allowedVideoOrigins: Set<URI> = DEFAULT_VIDEO_ORIGINS,
) : MediaDownloadEngine {
    private val mediaStore by lazy { MediaStore(allowedVideoOrigins) }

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
                "Failed to hash written image ${request.targetRelativePath}"
            }
            onProgress(size, size)
            EngineDownloadResult(
                relativePath = request.targetRelativePath,
                manifestPath = null,
                bytes = size,
                sha256 = sha,
            )
        }

        ArchiveAssetKind.VIDEO_HLS -> withContext(Dispatchers.IO) {
            val videoDirRel = ArchiveRelativePaths.parentOf(request.targetRelativePath)
            fileSystem.deleteRecursively(videoDirRel)
            val targetDir = Path.of(fileSystem.resolveAbsolutePath(videoDirRel))
            val result = mediaStore.downloadResumable(
                downloadId = request.taskId,
                postId = request.postId,
                mediaId = request.mediaId,
                source = VideoSource(quality = "h264", type = "hls", url = request.sourceUrl),
                target = targetDir,
            )
            val manifest = requireNotNull(result.manifest) { "Missing HLS archive manifest" }
            val total = manifest.playlist.bytes + manifest.totalBytes
            onProgress(total, total)
            EngineDownloadResult(
                relativePath = request.targetRelativePath,
                manifestPath = request.targetManifestRelativePath
                    ?: ArchiveRelativePaths.resolveSibling(request.targetRelativePath, "manifest.json"),
                bytes = total,
                sha256 = manifest.playlist.sha256,
            )
        }

        ArchiveAssetKind.VIDEO_MP4 -> withContext(Dispatchers.IO) {
            val videoDirRel = ArchiveRelativePaths.parentOf(request.targetRelativePath)
            fileSystem.deleteRecursively(videoDirRel)
            val targetDir = Path.of(fileSystem.resolveAbsolutePath(videoDirRel))
            val result = mediaStore.downloadResumable(
                downloadId = request.taskId,
                postId = request.postId,
                mediaId = request.mediaId,
                source = VideoSource(quality = "h264", type = "mp4", url = request.sourceUrl),
                target = targetDir,
            )
            val size = Files.size(result.entryFile)
            val sha = requireNotNull(fileSystem.sha256Hex(request.targetRelativePath)) {
                "Failed to hash written MP4 ${request.targetRelativePath}"
            }
            onProgress(size, size)
            EngineDownloadResult(
                relativePath = request.targetRelativePath,
                manifestPath = null,
                bytes = size,
                sha256 = sha,
            )
        }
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

    companion object {
        val DEFAULT_VIDEO_ORIGINS: Set<URI> = setOf(
            URI("https://hls.ohjzmm.cn"),
            URI("https://tx-vv.doudou520.online"),
            URI("https://mts.hhjd.mobi"),
        )
    }
}
