package com.app.mrds.data.download

import com.app.mrds.core.domain.ArchiveFileSystem
import com.app.mrds.core.domain.EngineDownloadRequest
import com.app.mrds.core.domain.EngineDownloadResult
import com.app.mrds.core.domain.MediaDownloadEngine
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.media.HlsPlaylist
import com.app.mrds.core.media.VideoArchiveFile
import com.app.mrds.core.media.VideoArchiveManifest
import com.app.mrds.core.model.ArchiveAssetKind
import com.app.mrds.core.network.readLimitedUtf8
import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.utils.io.cancel
import io.ktor.utils.io.readAvailable
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okio.Buffer
import platform.Foundation.NSData
import platform.Foundation.NSFileHandle
import platform.Foundation.NSFileManager
import platform.Foundation.closeFile
import platform.Foundation.create
import platform.Foundation.fileHandleForWritingAtPath
import platform.Foundation.seekToFileOffset
import platform.Foundation.truncateFileAtOffset
import platform.Foundation.writeData

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class IosMediaDownloadEngine(
    private val imageLoader: ArticleImageLoader,
    private val fileSystem: ArchiveFileSystem,
    httpClient: HttpClient? = null,
) : MediaDownloadEngine, AutoCloseable {
    private val ownsClient: Boolean = httpClient == null
    private val client: HttpClient = httpClient ?: HttpClient(Darwin) {
        expectSuccess = true
        followRedirects = true
        install(HttpTimeout) {
            connectTimeoutMillis = 15_000L
            socketTimeoutMillis = 30_000L
        }
    }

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

        ArchiveAssetKind.VIDEO_HLS -> downloadHls(request, onProgress)

        ArchiveAssetKind.VIDEO_MP4 -> downloadMp4(request, onProgress)
    }

    /** Pause cancels the coroutine job in DownloadCoordinator; keep staging and verified segments for resume. */
    override suspend fun pause(taskId: String) = Unit

    override suspend fun cancel(taskId: String) = withContext(Dispatchers.IO) {
        val parts = taskId.split(':')
        if (parts.size < 3 || parts[0] != "asset") return@withContext
        val postId = runCatching { ArchiveRelativePaths.validateSingleSegment(parts[1]) }.getOrNull()
            ?: return@withContext
        val mediaId = runCatching { ArchiveRelativePaths.validateSingleSegment(parts[2]) }.getOrNull()
            ?: return@withContext
        fileSystem.deleteRecursively("$postId/videos/$mediaId/.staging")
    }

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

    override fun close() {
        if (ownsClient) client.close()
    }

    private suspend fun downloadHls(
        request: EngineDownloadRequest,
        onProgress: suspend (bytesDownloaded: Long, totalBytes: Long?) -> Unit,
    ): EngineDownloadResult = withContext(Dispatchers.IO) {
        val playlistRel = request.targetRelativePath
        val videoDirRel = ArchiveRelativePaths.parentOf(playlistRel)
        val stagingDirRel = "$videoDirRel/.staging"
        val progressRel = "$stagingDirRel/progress.json"
        val manifestRel = request.targetManifestRelativePath ?: "$videoDirRel/manifest.json"

        var playlistUrl = request.sourceUrl
        var parsed = fetchAndParsePlaylist(playlistUrl)
        var masterDepth = 0
        while (parsed is HlsPlaylist.Master) {
            require(masterDepth < MAX_MASTER_DEPTH) { "Nested HLS master playlist depth exceeded" }
            val variant = parsed.select(Long.MAX_VALUE)
            playlistUrl = resolveMediaUri(playlistUrl, variant.uri)
            parsed = fetchAndParsePlaylist(playlistUrl)
            masterDepth++
        }
        val vod = parsed as? HlsPlaylist.Vod
            ?: throw IllegalArgumentException("Expected HLS VOD playlist at $playlistUrl")
        val segments = vod.segments

        val saved = fileSystem.readText(progressRel)?.let(HlsProgressCodec::decode)
        val completed = saved?.completed.orEmpty().toMutableMap()
        completed.keys.retainAll { it in segments.indices }

        val resolvedSegments = HashMap<Int, VideoArchiveFile>(segments.size)
        val keyCache = HashMap<String, ByteArray>()
        var downloadedBytes = 0L

        for ((index, segment) in segments.withIndex()) {
            currentCoroutineContext().ensureActive()
            val segRel = "$videoDirRel/$index.ts"
            val recorded = completed[index]
            if (recorded != null &&
                fileSystem.fileSize(segRel) == recorded.bytes &&
                fileSystem.sha256Hex(segRel) == recorded.sha256
            ) {
                val info = VideoArchiveFile(path = "$index.ts", bytes = recorded.bytes, sha256 = recorded.sha256)
                resolvedSegments[index] = info
                downloadedBytes += info.bytes
                onProgress(downloadedBytes, null)
                continue
            }
            completed.remove(index)

            val segmentUrl = resolveMediaUri(playlistUrl, segment.uri)
            val rawBytes = fetchBoundedBytes(segmentUrl, MAX_SEGMENT_BYTES)
            val plainBytes = if (segment.key != null) {
                val keyUrl = resolveMediaUri(playlistUrl, segment.key.uri)
                val keyBytes = keyCache[keyUrl] ?: fetchBoundedBytes(keyUrl, MAX_KEY_RESPONSE_BYTES).also { fetched ->
                    require(fetched.size == AES_128_KEY_BYTES) {
                        "Invalid AES-128 key length ${fetched.size} from $keyUrl"
                    }
                    keyCache[keyUrl] = fetched
                }
                val iv16 = segment.key.iv?.let(::parseHexIv) ?: sequenceToIv16(segment.sequence)
                HlsSegmentCipher.decrypt(keyBytes, iv16, rawBytes)
            } else {
                rawBytes
            }
            require(plainBytes.isNotEmpty() && (plainBytes[0].toInt() and 0xFF) == TS_SYNC_BYTE) {
                "HLS segment $index missing MPEG-TS sync byte 0x47"
            }

            fileSystem.writeBytesAtomic(segRel, plainBytes)
            val size = plainBytes.size.toLong()
            val sha = requireNotNull(fileSystem.sha256Hex(segRel)) { "Failed to hash segment $segRel" }
            resolvedSegments[index] = VideoArchiveFile(path = "$index.ts", bytes = size, sha256 = sha)
            completed[index] = HlsSegmentProgress(index = index, bytes = size, sha256 = sha)
            fileSystem.writeTextAtomic(progressRel, HlsProgressCodec.encode(playlistUrl, completed.values))
            downloadedBytes += size
            onProgress(downloadedBytes, null)
        }

        val segmentFiles = segments.indices.map { index ->
            requireNotNull(resolvedSegments[index]) { "Missing resolved HLS segment $index" }
        }
        val localPlaylist = vod.localIndex()
        val playlistBytes = localPlaylist.encodeToByteArray()
        // Publish playlist and manifest only after every segment is written and hashed.
        fileSystem.writeTextAtomic(playlistRel, localPlaylist)
        val playlistSha = requireNotNull(fileSystem.sha256Hex(playlistRel)) {
            "Failed to hash local HLS playlist $playlistRel"
        }
        val manifest = VideoArchiveManifest(
            postId = request.postId,
            mediaId = request.mediaId,
            downloadId = request.taskId,
            playlist = VideoArchiveFile(
                path = VideoArchiveManifest.PLAYLIST_NAME,
                bytes = playlistBytes.size.toLong(),
                sha256 = playlistSha,
            ),
            segments = segmentFiles,
            totalBytes = segmentFiles.sumOf { it.bytes },
        ).also { it.validateStructure() }
        fileSystem.writeTextAtomic(manifestRel, manifest.encodeToJson())
        fileSystem.deleteRecursively(stagingDirRel)

        val total = manifest.playlist.bytes + manifest.totalBytes
        onProgress(total, total)
        EngineDownloadResult(
            relativePath = playlistRel,
            manifestPath = manifestRel,
            bytes = total,
            sha256 = manifest.playlist.sha256,
        )
    }

    private suspend fun downloadMp4(
        request: EngineDownloadRequest,
        onProgress: suspend (bytesDownloaded: Long, totalBytes: Long?) -> Unit,
    ): EngineDownloadResult = withContext(Dispatchers.IO) {
        val videoDirRel = ArchiveRelativePaths.parentOf(request.targetRelativePath)
        val stagingDirRel = "$videoDirRel/.staging"
        val partRel = "$stagingDirRel/video.mp4.part"
        // Ensures the staging parent directory exists before opening NSFileHandle directly.
        fileSystem.writeTextAtomic("$stagingDirRel/.keep", "")

        val absPart = fileSystem.resolveAbsolutePath(partRel)
        val absFinal = fileSystem.resolveAbsolutePath(request.targetRelativePath)
        val fileManager = NSFileManager.defaultManager

        withMediaHttpErrors {
            val existingBytes = fileSystem.fileSize(partRel) ?: 0L
            client.prepareGet(request.sourceUrl) {
                if (existingBytes > 0L) {
                    header(HttpHeaders.Range, "bytes=$existingBytes-")
                }
            }.execute { response ->
                val contentRange = response.headers[HttpHeaders.ContentRange]
                val rangeStart = parseContentRangeStart(contentRange)
                val resumeAppend = existingBytes > 0L &&
                    response.status.value == HttpStatusCode.PartialContent.value &&
                    rangeStart == existingBytes
                val startOffset = if (resumeAppend) existingBytes else 0L
                val contentLength = response.headers[HttpHeaders.ContentLength]?.toLongOrNull()
                val totalExpected = parseContentRangeTotal(contentRange)
                    ?: contentLength?.let { it + startOffset }

                if (!resumeAppend && fileManager.fileExistsAtPath(absPart)) {
                    fileManager.removeItemAtPath(absPart, null)
                }
                if (!fileManager.fileExistsAtPath(absPart)) {
                    check(fileManager.createFileAtPath(absPart, null, null)) {
                        "Failed to create MP4 staging file"
                    }
                }

                val handle = requireNotNull(NSFileHandle.fileHandleForWritingAtPath(absPart)) {
                    "Failed to open MP4 staging file handle"
                }
                try {
                    if (!resumeAppend) {
                        handle.truncateFileAtOffset(0u)
                    }
                    handle.seekToFileOffset(startOffset.toULong())

                    val channel = response.bodyAsChannel()
                    val buffer = ByteArray(MP4_BUFFER_BYTES)
                    var written = startOffset
                    var lastReported = startOffset - MP4_PROGRESS_STEP_BYTES
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = channel.readAvailable(buffer, 0, buffer.size)
                        if (read < 0) break
                        if (read == 0) continue
                        val chunk = if (read == buffer.size) buffer else buffer.copyOf(read)
                        handle.writeData(chunk.toNsData())
                        written += read
                        if (written - lastReported >= MP4_PROGRESS_STEP_BYTES) {
                            lastReported = written
                            onProgress(written, totalExpected)
                        }
                    }
                    handle.truncateFileAtOffset(written.toULong())
                } finally {
                    handle.closeFile()
                }
            }
        }

        if (fileManager.fileExistsAtPath(absFinal)) {
            fileManager.removeItemAtPath(absFinal, null)
        }
        check(fileManager.moveItemAtPath(absPart, absFinal, null)) {
            "Failed to finalize MP4 archive ${request.targetRelativePath}"
        }
        fileSystem.deleteRecursively(stagingDirRel)

        val size = requireNotNull(fileSystem.fileSize(request.targetRelativePath)) {
            "Missing archived MP4 ${request.targetRelativePath}"
        }
        val sha = requireNotNull(fileSystem.sha256Hex(request.targetRelativePath)) {
            "Failed to hash MP4 ${request.targetRelativePath}"
        }
        onProgress(size, size)
        EngineDownloadResult(
            relativePath = request.targetRelativePath,
            manifestPath = null,
            bytes = size,
            sha256 = sha,
        )
    }

    private suspend fun fetchAndParsePlaylist(url: String): HlsPlaylist {
        val text = withMediaHttpErrors {
            client.prepareGet(url).execute { response -> response.readLimitedUtf8(MAX_PLAYLIST_BYTES) }
        }
        return try {
            HlsPlaylist.parse(text)
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException("Invalid HLS playlist at $url: ${e.message}", e)
        }
    }

    private suspend fun fetchBoundedBytes(url: String, maxBytes: Int): ByteArray = withMediaHttpErrors {
        client.prepareGet(url).execute { response ->
            val declared = response.headers[HttpHeaders.ContentLength]?.toLongOrNull()
            if (declared != null && declared > maxBytes) {
                throw IllegalArgumentException("Response exceeds $maxBytes bytes ($declared) for $url")
            }
            val channel = response.bodyAsChannel()
            val out = Buffer()
            val chunk = ByteArray(DOWNLOAD_READ_CHUNK_BYTES)
            var total = 0L
            while (true) {
                currentCoroutineContext().ensureActive()
                val read = channel.readAvailable(chunk, 0, chunk.size)
                if (read < 0) break
                if (read == 0) continue
                total += read
                if (total > maxBytes) {
                    channel.cancel()
                    throw IllegalArgumentException("Response exceeds $maxBytes bytes for $url")
                }
                out.write(chunk, 0, read)
            }
            out.readByteArray()
        }
    }

    private suspend fun <T> withMediaHttpErrors(block: suspend () -> T): T {
        try {
            return block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ResponseException) {
            val code = e.response.status.value
            if (code == 403 || code == 410) {
                throw IllegalStateException("Media URL expired (HTTP $code)", e)
            }
            throw IllegalStateException("Media request failed (HTTP $code)", e)
        }
    }

    private fun parseContentRangeStart(contentRange: String?): Long? {
        if (contentRange == null || !contentRange.startsWith("bytes ", ignoreCase = true)) return null
        return contentRange.substring(6).substringBefore('-').trim().toLongOrNull()
    }

    private fun parseContentRangeTotal(contentRange: String?): Long? {
        val slash = contentRange?.lastIndexOf('/') ?: -1
        if (contentRange == null || slash < 0) return null
        return contentRange.substring(slash + 1).trim().toLongOrNull()
    }

    private fun ByteArray.toNsData(): NSData {
        if (isEmpty()) return NSData()
        return usePinned { pinned ->
            NSData.create(bytes = pinned.addressOf(0), length = size.toULong())
        }
    }

    private companion object {
        const val MAX_MASTER_DEPTH: Int = 3
        const val MAX_PLAYLIST_BYTES: Int = 4 * 1024 * 1024
        const val MAX_KEY_RESPONSE_BYTES: Int = 64
        const val AES_128_KEY_BYTES: Int = 16
        const val MAX_SEGMENT_BYTES: Int = 256 * 1024 * 1024
        const val TS_SYNC_BYTE: Int = 0x47
        const val MP4_BUFFER_BYTES: Int = 64 * 1024
        const val MP4_PROGRESS_STEP_BYTES: Long = 256L * 1024L
        const val DOWNLOAD_READ_CHUNK_BYTES: Int = 64 * 1024
    }
}
