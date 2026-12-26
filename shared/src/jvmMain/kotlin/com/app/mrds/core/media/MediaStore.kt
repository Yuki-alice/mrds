package com.app.mrds.core.media

import com.app.mrds.core.network.origin
import com.app.mrds.core.parser.VideoSource
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.nio.file.StandardOpenOption
import java.security.MessageDigest
import java.time.Duration
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

internal class InsufficientStorageException(
    val requiredBytes: Long,
    val availableBytes: Long,
) : IOException("Insufficient storage: required=$requiredBytes available=$availableBytes")

internal class MediaExpiredException(
    val statusCode: Int,
) : IOException("Media URL expired: HTTP $statusCode")

internal data class ResumeDownloadResult(
    val targetDir: Path,
    val entryFile: Path,
    val manifest: VideoArchiveManifest?,
    val resumed: Boolean,
    val bytesTransferred: Long,
    val segmentsSkipped: Int,
    val refreshedUrlCount: Int,
)

/** Blocking JVM adapter. Media origins are explicitly approved independently of the page mirrors. */
internal class MediaStore(
    allowed: Set<URI>,
    private val allowPublicHttpsOrigins: Boolean = false,
) {
    private val origins = allowed.map { it.origin() }.toSet()
    private val client = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(8))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build()

    private fun requireApproved(uri: URI) {
        if (allowPublicHttpsOrigins) {
            require(uri.scheme.equals("https", ignoreCase = true) && isPublicMediaHost(uri.host.orEmpty())) {
                "Unapproved media origin"
            }
        } else {
            require(uri.origin() in origins) { "Unapproved media origin" }
        }
    }

    private fun requireApprovedResponse(response: HttpResponse<*>) {
        requireApproved(response.uri())
    }

    private fun request(uri: URI, headers: Map<String, String> = emptyMap()): HttpRequest {
        requireApproved(uri)
        val builder = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(30)).GET()
        headers.forEach { (k, v) -> builder.header(k, v) }
        return builder.build()
    }

    private fun readKey(uri: URI): SecretKeySpec {
        val response = client.send(request(uri), HttpResponse.BodyHandlers.ofInputStream())
        requireApprovedResponse(response)
        return response.body().use {
            val code = response.statusCode()
            if (code == 403 || code == 410) throw MediaExpiredException(code)
            if (code != 200) throw IOException("HLS key HTTP $code")
            val bytes = it.readNBytes(17)
            try {
                require(bytes.size == 16) { "Invalid HLS key length" }
                SecretKeySpec(bytes, "AES")
            } finally {
                bytes.fill(0)
            }
        }
    }

    private fun fetch(uri: URI, destination: Path, limit: Long, cipher: Cipher? = null): Long {
        val response = client.send(request(uri), HttpResponse.BodyHandlers.ofInputStream())
        requireApprovedResponse(response)
        return response.body().use { input ->
            val code = response.statusCode()
            if (code == 403 || code == 410) throw MediaExpiredException(code)
            if (code != 200) throw IOException("Media HTTP $code")
            val length = response.headers().firstValueAsLong("Content-Length").orElse(-1)
            require(length <= limit)
            var size = 0L
            Files.newOutputStream(destination).use { output ->
                val buffer = ByteArray(65536)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    size += count
                    require(size <= limit) { "Media exceeds limit" }
                    if (cipher == null) output.write(buffer, 0, count)
                    else cipher.update(buffer, 0, count)?.let { output.write(it) }
                }
                if (size == 0L || (length >= 0 && size != length)) throw IOException("Incomplete media")
                if (cipher != null) output.write(cipher.doFinal())
            }
            size
        }
    }

    fun image(original: ByteArray, target: Path): Path = stage(target) { dir ->
        Files.write(dir.resolve("image"), original)
    }

    fun video(source: VideoSource, target: Path, maxBitrate: Long = Long.MAX_VALUE): Path = stage(target) { dir ->
        val uri = URI(source.url)
        when (source.type) {
            "mp4" -> {
                val mp4 = dir.resolve("video.mp4")
                fetch(uri, mp4, 2L shl 30)
                validateMp4Header(mp4)
                mp4
            }
            "hls" -> saveHls(uri, dir, maxBitrate)
            else -> throw IllegalArgumentException("Unknown video format")
        }
    }

    fun playlist(uri: URI): HlsPlaylist {
        val response = client.send(request(uri), HttpResponse.BodyHandlers.ofInputStream())
        requireApprovedResponse(response)
        return response.body().use {
            val code = response.statusCode()
            if (code == 403 || code == 410) throw MediaExpiredException(code)
            if (code != 200) throw IOException("Playlist HTTP $code")
            val limit = 2 shl 20
            val bytes = it.readNBytes(limit + 1)
            require(bytes.size <= limit) { "Playlist too large" }
            HlsPlaylist.parse(bytes.decodeToString())
        }
    }

    fun downloadResumable(
        downloadId: String,
        postId: String,
        mediaId: String,
        source: VideoSource,
        target: Path,
        maxBitrate: Long = Long.MAX_VALUE,
        minFreeBytes: Long = 16L shl 20,
        refreshSource: (() -> VideoSource)? = null,
    ): ResumeDownloadResult {
        require(downloadId.isNotBlank())
        require(Files.notExists(target)) { "Target archive already exists: $target" }
        val parent = Files.createDirectories(target.toAbsolutePath().parent)
        val available = Files.getFileStore(parent).usableSpace
        if (available < minFreeBytes) {
            throw InsufficientStorageException(minFreeBytes, available)
        }
        val safeId = downloadId.replace(Regex("""[^a-zA-Z0-9._-]"""), "_")
        val staging = Files.createDirectories(parent.resolve(".part-$safeId"))
        return when (source.type) {
            "hls" -> downloadHlsResumable(
                downloadId, postId, mediaId, source, staging, target, maxBitrate, refreshSource,
            )
            "mp4" -> downloadMp4Resumable(source, staging, target, refreshSource)
            else -> throw IllegalArgumentException("Unknown video format: ${source.type}")
        }
    }

    private fun downloadHlsResumable(
        downloadId: String,
        postId: String,
        mediaId: String,
        initialSource: VideoSource,
        staging: Path,
        target: Path,
        maxBitrate: Long,
        refreshSource: (() -> VideoSource)?,
    ): ResumeDownloadResult {
        var currentSource = initialSource
        var refreshedCount = 0
        var bytesTransferred = 0L
        var segmentsSkipped = 0
        var resumed = false

        fun resolveVod(start: URI): Pair<URI, HlsPlaylist.Vod> {
            var uri = start
            repeat(3) {
                when (val list = playlist(uri)) {
                    is HlsPlaylist.Master -> uri = uri.resolve(list.select(maxBitrate).uri)
                    is HlsPlaylist.Vod -> return uri to list
                }
            }
            throw IOException("Too many nested playlists")
        }

        var (baseUri, vod) = try {
            resolveVod(URI(currentSource.url))
        } catch (e: MediaExpiredException) {
            val refresh = refreshSource ?: throw e
            currentSource = refresh()
            refreshedCount++
            resolveVod(URI(currentSource.url))
        }

        val keys = mutableMapOf<String, SecretKeySpec>()
        val segmentEntries = mutableListOf<VideoArchiveFile>()
        var totalSize = 0L

        var index = 0
        while (index < vod.segments.size) {
            val segment = vod.segments[index]
            val segPath = staging.resolve("$index.ts")
            if (Files.isRegularFile(segPath) && isValidMpegTs(segPath)) {
                val size = Files.size(segPath)
                totalSize += size
                segmentsSkipped++
                resumed = true
                segmentEntries.add(VideoArchiveFile("$index.ts", size, sha256Hex(segPath)))
                index++
                continue
            }

            try {
                val cipher = segment.key?.let { info ->
                    val resolvedKeyUri = baseUri.resolve(info.uri)
                    val key = keys.getOrPut(resolvedKeyUri.toASCIIString()) { readKey(resolvedKeyUri) }
                    val iv = info.iv ?: segment.sequence.toString(16).padStart(32, '0')
                    Cipher.getInstance("AES/CBC/PKCS5Padding").apply {
                        init(Cipher.DECRYPT_MODE, key, IvParameterSpec(iv.hexToByteArray()))
                    }
                }
                val tmp = staging.resolve("$index.ts.tmp")
                val fetched = fetch(baseUri.resolve(segment.uri), tmp, minOf(64L shl 20, (2L shl 30) - totalSize), cipher)
                bytesTransferred += fetched
                require(isValidMpegTs(tmp)) { "Expected MPEG-TS" }
                Files.move(tmp, segPath, ATOMIC_MOVE, REPLACE_EXISTING)
                val size = Files.size(segPath)
                totalSize += size
                segmentEntries.add(VideoArchiveFile("$index.ts", size, sha256Hex(segPath)))
                index++
            } catch (e: MediaExpiredException) {
                if (refreshSource == null || refreshedCount > 0) throw e
                val previousCount = vod.segments.size
                currentSource = refreshSource()
                refreshedCount++
                keys.clear()
                val refreshed = resolveVod(URI(currentSource.url))
                require(refreshed.second.segments.size == previousCount) { "Refreshed playlist changed segment count" }
                baseUri = refreshed.first
                vod = refreshed.second
            }
        }

        val playlistPath = staging.resolve(VideoArchiveManifest.PLAYLIST_NAME)
        val playlistText = vod.localIndex()
        Files.writeString(playlistPath, playlistText)
        val playlistBytes = playlistText.encodeToByteArray()

        val manifest = VideoArchiveManifest(
            postId = postId,
            mediaId = mediaId,
            downloadId = downloadId,
            playlist = VideoArchiveFile(
                path = VideoArchiveManifest.PLAYLIST_NAME,
                bytes = playlistBytes.size.toLong(),
                sha256 = sha256Hex(playlistBytes),
            ),
            segments = segmentEntries,
            totalBytes = totalSize,
        ).also { it.validateStructure() }

        Files.writeString(staging.resolve("manifest.json"), manifest.encodeToJson())
        Files.move(staging, target, ATOMIC_MOVE)
        return ResumeDownloadResult(
            targetDir = target,
            entryFile = target.resolve(VideoArchiveManifest.PLAYLIST_NAME),
            manifest = manifest,
            resumed = resumed,
            bytesTransferred = bytesTransferred,
            segmentsSkipped = segmentsSkipped,
            refreshedUrlCount = refreshedCount,
        )
    }

    private fun downloadMp4Resumable(
        initialSource: VideoSource,
        staging: Path,
        target: Path,
        refreshSource: (() -> VideoSource)?,
    ): ResumeDownloadResult {
        var currentSource = initialSource
        var refreshedCount = 0
        var bytesTransferred = 0L
        var resumed = false
        val partFile = staging.resolve("video.mp4.part")
        val etagFile = staging.resolve("video.mp4.etag")

        repeat(2) {
            val existing = if (Files.isRegularFile(partFile)) Files.size(partFile) else 0L
            val savedEtag = if (Files.isRegularFile(etagFile)) {
                Files.readString(etagFile).trim().takeIf { it.isNotEmpty() }
            } else {
                null
            }
            val headers = buildMap {
                if (existing > 0L) {
                    put("Range", "bytes=$existing-")
                    if (savedEtag != null) put("If-Range", savedEtag)
                }
            }
            val response = client.send(request(URI(currentSource.url), headers), HttpResponse.BodyHandlers.ofInputStream())
            requireApprovedResponse(response)
            var shouldRetryAfterRefresh = false
            response.body().use { input ->
                val code = response.statusCode()
                if (code == 403 || code == 410) {
                    if (refreshSource != null && refreshedCount == 0) {
                        currentSource = refreshSource()
                        refreshedCount++
                        shouldRetryAfterRefresh = true
                        return@use
                    }
                    throw MediaExpiredException(code)
                }
                val newEtag = response.headers().firstValue("ETag").orElse(null)
                val contentLength = response.headers().firstValueAsLong("Content-Length").orElse(-1L)
                when (code) {
                    206 -> {
                        require(existing > 0L) { "Unexpected 206 without Range request" }
                        val contentRange = response.headers().firstValue("Content-Range").orElse("")
                        val match = Regex("""bytes (\d+)-(\d+)/(\d+|\*)""").matchEntire(contentRange)
                            ?: throw IOException("Invalid Content-Range: $contentRange")
                        val start = match.groupValues[1].toLong()
                        require(start == existing) { "Range start mismatch: $start vs $existing" }
                        resumed = true
                        bytesTransferred += streamToFile(input, partFile, append = true, expectedRead = contentLength)
                    }
                    200 -> {
                        if (newEtag != null) Files.writeString(etagFile, newEtag) else Files.deleteIfExists(etagFile)
                        bytesTransferred += streamToFile(input, partFile, append = false, expectedRead = contentLength)
                    }
                    else -> throw IOException("Media HTTP $code")
                }
                if (newEtag != null && code == 206) Files.writeString(etagFile, newEtag)
            }
            if (!shouldRetryAfterRefresh) {
                val finalMp4 = staging.resolve("video.mp4")
                validateMp4Header(partFile)
                Files.move(partFile, finalMp4, ATOMIC_MOVE, REPLACE_EXISTING)
                Files.deleteIfExists(etagFile)
                Files.move(staging, target, ATOMIC_MOVE)
                return ResumeDownloadResult(
                    targetDir = target,
                    entryFile = target.resolve("video.mp4"),
                    manifest = null,
                    resumed = resumed,
                    bytesTransferred = bytesTransferred,
                    segmentsSkipped = 0,
                    refreshedUrlCount = refreshedCount,
                )
            }
        }
        throw IOException("MP4 download failed after refresh")
    }

    private fun streamToFile(input: java.io.InputStream, destination: Path, append: Boolean, expectedRead: Long): Long {
        val options = if (append) {
            arrayOf(StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.APPEND)
        } else {
            arrayOf(StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)
        }
        var written = 0L
        Files.newOutputStream(destination, *options).use { output ->
            val buffer = ByteArray(65536)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                written += count
                require(written <= (2L shl 30)) { "Media exceeds limit" }
                output.write(buffer, 0, count)
            }
        }
        if (written == 0L || (expectedRead >= 0L && written != expectedRead)) {
            throw IOException("Incomplete media transfer: read=$written expected=$expectedRead")
        }
        return written
    }

    private fun validateMp4Header(mp4: Path) {
        Files.newInputStream(mp4).use { stream ->
            val header = stream.readNBytes(12)
            if (header.size < 12 || header.decodeToString(4, 8) != "ftyp") {
                throw IOException("Invalid MP4 header")
            }
        }
    }

    private fun isValidMpegTs(path: Path): Boolean {
        val size = Files.size(path)
        if (size <= 0L || size % 188L != 0L) return false
        val required = minOf(size, 377L).toInt()
        val bytes = Files.newInputStream(path).use { it.readNBytes(required) }
        if (bytes.size < required) return false
        return (0 until required step 188).all { offset -> bytes[offset].toInt() == 0x47 }
    }

    private fun sha256Hex(path: Path): String = sha256Hex(Files.readAllBytes(path))

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun saveHls(start: URI, dir: Path, maxBitrate: Long): Path {
        var uri = start
        val index = dir.resolve("index.m3u8")
        repeat(3) {
            when (val list = playlist(uri)) {
                is HlsPlaylist.Master -> uri = uri.resolve(list.select(maxBitrate).uri)
                is HlsPlaylist.Vod -> {
                    var total = 0L
                    val keys = mutableMapOf<HlsPlaylist.Aes128, SecretKeySpec>()
                    list.segments.forEachIndexed { i, segment ->
                        val path = dir.resolve("$i.ts")
                        val cipher = segment.key?.let { info ->
                            val key = keys.getOrPut(info) { readKey(uri.resolve(info.uri)) }
                            val iv = info.iv ?: segment.sequence.toString(16).padStart(32, '0')
                            Cipher.getInstance("AES/CBC/PKCS5Padding").apply {
                                init(Cipher.DECRYPT_MODE, key, IvParameterSpec(iv.hexToByteArray()))
                            }
                        }
                        fetch(uri.resolve(segment.uri), path, minOf(64L shl 20, (2L shl 30) - total), cipher)
                        total += Files.size(path)
                        require(isValidMpegTs(path)) { "Expected MPEG-TS" }
                    }
                    Files.writeString(index, list.localIndex())
                    return index
                }
            }
        }
        throw IOException("Too many nested playlists")
    }

    // Publish a whole new directory only after all parts have arrived.
    private fun stage(target: Path, save: (Path) -> Path): Path {
        require(Files.notExists(target))
        val staging = Files.createTempDirectory(target.toAbsolutePath().parent, ".partial-")
        try {
            val name = save(staging).fileName
            Files.move(staging, target, ATOMIC_MOVE)
            return target.resolve(name)
        } finally {
            if (Files.exists(staging)) staging.toFile().deleteRecursively()
        }
    }
}
