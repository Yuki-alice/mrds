package com.app.mrds.data.download

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import com.app.mrds.core.domain.ArchiveFileSystem
import com.app.mrds.core.domain.EngineDownloadRequest
import com.app.mrds.core.domain.EngineDownloadResult
import com.app.mrds.core.domain.MediaDownloadEngine
import com.app.mrds.core.media.ArticleArchiveVerifier
import com.app.mrds.core.media.ArticleDownloadStore
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.ArchiveAssetKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

@OptIn(UnstableApi::class)
internal class AndroidMediaDownloadEngine(
    private val appContext: Context,
    private val imageLoader: ArticleImageLoader,
    private val fileSystem: ArchiveFileSystem,
) : MediaDownloadEngine {
    private val store: ArticleDownloadStore by lazy { ArticleDownloadStore.get(appContext) }

    override suspend fun downloadAsset(
        request: EngineDownloadRequest,
        onProgress: suspend (bytesDownloaded: Long, totalBytes: Long?) -> Unit,
    ): EngineDownloadResult = when (request.kind) {
        ArchiveAssetKind.IMAGE -> {
            val loaded = imageLoader.load(request.sourceUrl)
            val originalBytes = imageLoader.original(loaded)
            fileSystem.writeBytesAtomic(request.targetRelativePath, originalBytes)
            val size = originalBytes.size.toLong()
            val sha = fileSystem.sha256Hex(request.targetRelativePath)
                ?: ArticleArchiveVerifier.sha256Hex(originalBytes)
            onProgress(size, size)
            EngineDownloadResult(
                relativePath = request.targetRelativePath,
                manifestPath = null,
                bytes = size,
                sha256 = sha,
            )
        }

        ArchiveAssetKind.VIDEO_HLS -> withContext(Dispatchers.IO) {
            store.ensureDiskSpace(MIN_FREE_BYTES)
            val downloadId = store.enqueueHls(request.postId, request.mediaId, request.sourceUrl, foreground = true)
            awaitDownloadCompletion(downloadId, onProgress)
            val playlistFile = File(fileSystem.resolveAbsolutePath(request.targetRelativePath))
            val targetDir = requireNotNull(playlistFile.parentFile).apply { mkdirs() }
            val manifest = store.exportArchiveFromCache(request.postId, request.mediaId, downloadId, targetDir)
            EngineDownloadResult(
                relativePath = request.targetRelativePath,
                manifestPath = ArchiveRelativePaths.resolveSibling(
                    request.targetRelativePath,
                    ArticleArchiveVerifier.MANIFEST_NAME,
                ),
                bytes = manifest.playlist.bytes + manifest.totalBytes,
                sha256 = manifest.playlist.sha256,
            )
        }

        ArchiveAssetKind.VIDEO_MP4 -> withContext(Dispatchers.IO) {
            store.ensureDiskSpace(MIN_FREE_BYTES)
            val downloadId = store.enqueueMp4(request.postId, request.mediaId, request.sourceUrl, foreground = true)
            awaitDownloadCompletion(downloadId, onProgress)
            val targetFile = File(fileSystem.resolveAbsolutePath(request.targetRelativePath))
            val mp4File = store.exportMp4FromCache(request.postId, request.mediaId, downloadId, targetFile)
            EngineDownloadResult(
                relativePath = request.targetRelativePath,
                manifestPath = null,
                bytes = mp4File.bytes,
                sha256 = mp4File.sha256,
            )
        }
    }

    override suspend fun pause(taskId: String) = withContext(Dispatchers.IO) {
        val downloadId = toStoreDownloadId(taskId) ?: return@withContext
        store.pause(downloadId, foreground = false)
    }

    override suspend fun cancel(taskId: String) = withContext(Dispatchers.IO) {
        val downloadId = toStoreDownloadId(taskId) ?: return@withContext
        store.remove(downloadId, foreground = false)
    }

    override suspend fun verifyVideoArchive(relativeDir: String): Boolean = withContext(Dispatchers.IO) {
        val dir = File(fileSystem.resolveAbsolutePath(relativeDir))
        ArticleArchiveVerifier.verify(dir).valid
    }

    private suspend fun awaitDownloadCompletion(
        downloadId: String,
        onProgress: suspend (bytesDownloaded: Long, totalBytes: Long?) -> Unit,
    ) {
        var lastBytes = -1L
        while (true) {
            val snapshot = store.snapshot(downloadId)
            if (snapshot != null) {
                val total = snapshot.contentLength.takeIf { it > 0L }
                if (snapshot.bytesDownloaded != lastBytes) {
                    lastBytes = snapshot.bytesDownloaded
                    onProgress(snapshot.bytesDownloaded, total)
                }
                when (snapshot.state) {
                    Download.STATE_COMPLETED -> return
                    Download.STATE_FAILED -> throw IOException("Media3 download failed (reason=${snapshot.failureReason})")
                    Download.STATE_REMOVING -> throw IOException("Media3 download removed")
                    Download.STATE_STOPPED -> throw IOException("Media3 download stopped (reason=${snapshot.stopReason})")
                }
            }
            delay(250L)
        }
    }

    private fun toStoreDownloadId(taskId: String): String? {
        if (!taskId.startsWith("asset:")) return null
        val remainder = taskId.removePrefix("asset:")
        return remainder.takeIf { ':' in it }
    }

    private companion object {
        const val MIN_FREE_BYTES = 16L shl 20
    }
}
