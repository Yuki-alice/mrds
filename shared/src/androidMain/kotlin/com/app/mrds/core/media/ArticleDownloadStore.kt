package com.app.mrds.core.media

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import androidx.annotation.OptIn
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheKeyFactory
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadHelper
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import org.openani.mediamp.exoplayer.ExoPlayerMediampPlayer
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.URI
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.coroutines.CoroutineContext

@OptIn(UnstableApi::class)
internal class InsufficientStorageException(
    val requiredBytes: Long,
    val availableBytes: Long,
) : IOException("Insufficient storage: required=$requiredBytes available=$availableBytes")

@OptIn(UnstableApi::class)
internal class ArticleDownloadStore private constructor(private val appContext: Context) {

    data class DownloadSnapshot(
        val id: String,
        val state: Int,
        val stateName: String,
        val bytesDownloaded: Long,
        val contentLength: Long,
        val percentDownloaded: Float,
        val stopReason: Int,
        val failureReason: Int,
    )

    data class TelemetrySnapshot(
        val bytesTransferred: Long,
        val requestCount: Int,
        val tsStartedNames: List<String>,
        val tsEndedNames: List<String>,
    )

    data class CacheAudit(
        val downloadId: String,
        val segmentCount: Int,
        val keyCount: Int,
        val totalCachedBytes: Long,
        val complete: Boolean,
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private val allowedHosts = CopyOnWriteArraySet<String>().apply {
        addAll(DEFAULT_ALLOWED_HOSTS)
    }

    @Volatile
    internal var allowLoopbackForVerification: Boolean = false

    @Volatile
    internal var extraInterceptor: Interceptor? = null

    @Volatile
    internal var onTsSegmentEnded: ((tsName: String, distinctEndedCount: Int) -> Unit)? = null

    private val netBytesTransferred = AtomicLong(0L)
    private val netRequestCount = AtomicInteger(0)
    private val tsStarted = CopyOnWriteArrayList<String>()
    private val tsEnded = CopyOnWriteArrayList<String>()

    val media3Dir: File = File(appContext.filesDir, "media3-downloads").apply { mkdirs() }
    val archivesDir: File = File(appContext.filesDir, "archives").apply { mkdirs() }

    private val databaseProvider = StandaloneDatabaseProvider(appContext)
    val cache: SimpleCache = SimpleCache(media3Dir, NoOpCacheEvictor(), databaseProvider)

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .addInterceptor { chain ->
            val request = chain.request()
            val url = request.url
            val publicOk = url.scheme == "https" && url.host in allowedHosts
            val loopbackOk = allowLoopbackForVerification && url.scheme == "http" && url.host == "127.0.0.1"
            if (!publicOk && !loopbackOk) {
                throw IOException("Unapproved media origin: ${url.host}")
            }
            val hook = extraInterceptor
            if (hook != null) {
                hook.intercept(chain)
            } else {
                chain.proceed(request)
            }
        }
        .build()

    private val telemetryListener = object : TransferListener {
        private val transferBytes = java.util.concurrent.ConcurrentHashMap<DataSpec, AtomicLong>()

        override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {
            if (!isNetwork) return
            netRequestCount.incrementAndGet()
        }

        override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {
            if (!isNetwork) return
            transferBytes[dataSpec] = AtomicLong(0L)
            val name = tsFileName(dataSpec.uri)
            if (name != null && name !in tsStarted) {
                tsStarted.add(name)
            }
        }

        override fun onBytesTransferred(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean, bytesTransferred: Int) {
            if (!isNetwork || bytesTransferred <= 0) return
            netBytesTransferred.addAndGet(bytesTransferred.toLong())
            transferBytes[dataSpec]?.addAndGet(bytesTransferred.toLong())
        }

        override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {
            if (!isNetwork) return
            val transferred = transferBytes.remove(dataSpec)?.get() ?: 0L
            val name = tsFileName(dataSpec.uri)
            if (name != null && transferred > 0L && name !in tsEnded) {
                tsEnded.add(name)
                onTsSegmentEnded?.invoke(name, tsEnded.size)
            }
        }

        private fun tsFileName(uri: Uri): String? {
            val segment = uri.lastPathSegment ?: return null
            return if (segment.endsWith(".ts")) segment else null
        }
    }

    private val upstreamDataSourceFactory: DataSource.Factory =
        OkHttpDataSource.Factory(okHttpClient).setTransferListener(telemetryListener)

    val downloadManager: DownloadManager = onMainSync {
        DownloadManager(
            appContext,
            databaseProvider,
            cache,
            upstreamDataSourceFactory,
            Executors.newFixedThreadPool(2),
        ).apply {
            maxParallelDownloads = 1
            minRetryCount = 3
        }
    }

    val offlineCacheDataSourceFactory: CacheDataSource.Factory = CacheDataSource.Factory()
        .setCache(cache)
        .setUpstreamDataSourceFactory { OfflineOnlyDataSource() }
        .setCacheWriteDataSinkFactory(null)
        .setFlags(0)

    fun allowHost(host: String) {
        if (host.isNotBlank()) allowedHosts.add(host)
    }

    fun resetTelemetry() {
        netBytesTransferred.set(0L)
        netRequestCount.set(0)
        tsStarted.clear()
        tsEnded.clear()
    }

    fun telemetrySnapshot(): TelemetrySnapshot = TelemetrySnapshot(
        bytesTransferred = netBytesTransferred.get(),
        requestCount = netRequestCount.get(),
        tsStartedNames = tsStarted.toList(),
        tsEndedNames = tsEnded.toList(),
    )

    fun archiveDir(postId: String, mediaId: String): File =
        File(File(archivesDir, postId), mediaId)

    fun availableStorageBytes(): Long = StatFs(appContext.filesDir.path).availableBytes

    fun ensureDiskSpace(minRequiredBytes: Long) {
        val available = availableStorageBytes()
        if (available < minRequiredBytes) {
            throw InsufficientStorageException(minRequiredBytes, available)
        }
    }

    fun enqueueHls(postId: String, mediaId: String, uri: String, foreground: Boolean = true): String {
        val parsed = Uri.parse(uri)
        val host = requireNotNull(parsed.host) { "Missing host" }
        allowHost(host)
        val id = downloadId(postId, mediaId)
        val request = DownloadRequest.Builder(id, parsed)
            .setMimeType(MimeTypes.APPLICATION_M3U8)
            .setData("$postId\n$mediaId".encodeToByteArray())
            .build()
        DownloadService.sendAddDownload(appContext, ArticleDownloadService::class.java, request, foreground)
        return id
    }

    fun enqueueMp4(postId: String, mediaId: String, uri: String, foreground: Boolean = true): String {
        val parsed = Uri.parse(uri)
        val host = requireNotNull(parsed.host) { "Missing host" }
        if (parsed.scheme == "https") allowHost(host)
        val id = downloadId(postId, mediaId)
        val request = DownloadRequest.Builder(id, parsed)
            .setMimeType(MimeTypes.VIDEO_MP4)
            .setCustomCacheKey(id)
            .setData("$postId\n$mediaId\nmp4".encodeToByteArray())
            .build()
        DownloadService.sendAddDownload(appContext, ArticleDownloadService::class.java, request, foreground)
        return id
    }

    fun refreshDownloadUri(
        postId: String,
        mediaId: String,
        newUri: String,
        isMp4: Boolean,
        foreground: Boolean = true,
    ): String {
        val parsed = Uri.parse(newUri)
        val host = requireNotNull(parsed.host) { "Missing host" }
        if (parsed.scheme == "https") allowHost(host)
        val id = downloadId(postId, mediaId)
        val builder = DownloadRequest.Builder(id, parsed)
            .setMimeType(if (isMp4) MimeTypes.VIDEO_MP4 else MimeTypes.APPLICATION_M3U8)
            .setData("$postId\n$mediaId\n${if (isMp4) "mp4" else "hls"}".encodeToByteArray())
        if (isMp4) builder.setCustomCacheKey(id)
        DownloadService.sendAddDownload(appContext, ArticleDownloadService::class.java, builder.build(), foreground)
        return id
    }

    fun exportMp4FromCache(
        postId: String,
        mediaId: String,
        downloadId: String,
        targetFile: File = File(archiveDir(postId, mediaId), "video.mp4"),
    ): VideoArchiveFile {
        val download = requireNotNull(getDownload(downloadId)) { "Missing download $downloadId" }
        require(download.state == Download.STATE_COMPLETED) { "Download not completed: ${download.state}" }
        val parent = requireNotNull(targetFile.absoluteFile.parentFile).apply { mkdirs() }
        val temp = File.createTempFile("mp4-", ".tmp", parent)
        try {
            val spec = DataSpec.Builder()
                .setUri(download.request.uri)
                .setKey(download.request.customCacheKey)
                .build()
            val ds = offlineCacheDataSourceFactory.createDataSource()
            try {
                ds.open(spec)
                temp.outputStream().use { out ->
                    val buf = ByteArray(65_536)
                    while (true) {
                        val read = ds.read(buf, 0, buf.size)
                        if (read < 0) break
                        out.write(buf, 0, read)
                    }
                }
            } finally {
                ds.close()
            }
            val header = temp.inputStream().use { it.readNBytes(12) }
            require(header.size >= 12 && header.decodeToString(4, 8) == "ftyp") { "Invalid exported MP4 header" }
            if (targetFile.exists()) check(targetFile.delete())
            check(temp.renameTo(targetFile)) { "Failed to publish MP4 archive" }
            return VideoArchiveFile(
                path = targetFile.name,
                bytes = targetFile.length(),
                sha256 = ArticleArchiveVerifier.sha256Hex(targetFile),
            )
        } finally {
            if (temp.exists()) temp.delete()
        }
    }

    fun pause(downloadId: String, foreground: Boolean = false) {
        DownloadService.sendSetStopReason(
            appContext,
            ArticleDownloadService::class.java,
            downloadId,
            STOP_REASON_USER_PAUSED,
            foreground,
        )
    }

    fun resume(downloadId: String, foreground: Boolean = true) {
        DownloadService.sendSetStopReason(
            appContext,
            ArticleDownloadService::class.java,
            downloadId,
            Download.STOP_REASON_NONE,
            foreground,
        )
    }

    fun remove(downloadId: String, foreground: Boolean = false) {
        DownloadService.sendRemoveDownload(appContext, ArticleDownloadService::class.java, downloadId, foreground)
    }

    fun pauseAllForTimeout() {
        onMainSync {
            downloadManager.setStopReason(null, STOP_REASON_FGS_TIMEOUT)
        }
    }

    fun getDownload(downloadId: String): Download? =
        downloadManager.downloadIndex.getDownload(downloadId)

    fun snapshot(downloadId: String): DownloadSnapshot? = onMainSync {
        val active = downloadManager.currentDownloads.firstOrNull { it.request.id == downloadId }
        val dl = if (active != null && active.state != Download.STATE_STOPPED) {
            active
        } else {
            downloadManager.downloadIndex.getDownload(downloadId) ?: active ?: return@onMainSync null
        }
        DownloadSnapshot(
            id = dl.request.id,
            state = dl.state,
            stateName = stateName(dl.state),
            bytesDownloaded = dl.bytesDownloaded,
            contentLength = dl.contentLength,
            percentDownloaded = dl.percentDownloaded,
            stopReason = dl.stopReason,
            failureReason = dl.failureReason,
        )
    }

    fun createCachePlaybackPlayer(
        context: Context,
        coroutineContext: CoroutineContext,
        downloadId: String,
    ): ExoPlayerMediampPlayer {
        val download = requireNotNull(getDownload(downloadId)) { "Missing download $downloadId" }
        require(download.state == Download.STATE_COMPLETED) { "Download $downloadId not completed (${download.state})" }
        return ExoPlayerMediampPlayer(
            context = context,
            parentCoroutineContext = coroutineContext,
            mediaSourceInterceptor = { _, _ ->
                DownloadHelper.createMediaSource(download.request, offlineCacheDataSourceFactory)
            },
        )
    }

    fun verifyCachedHls(downloadId: String): CacheAudit {
        val download = requireNotNull(getDownload(downloadId)) { "Missing download $downloadId" }
        require(download.state == Download.STATE_COMPLETED) { "Download not completed: ${download.state}" }
        val (baseUri, vod) = resolveVodFromCache(download.request.uri)
        val keyUris = vod.segments.mapNotNull { it.key?.uri }.distinct()
        var totalCached = 0L
        var complete = true
        for (keyUri in keyUris) {
            val resolved = baseUri.resolve(keyUri).toASCIIString()
            val cached = cachedBytesForUri(resolved)
            if (cached <= 0L) complete = false else totalCached += cached
        }
        for (segment in vod.segments) {
            val resolved = baseUri.resolve(segment.uri).toASCIIString()
            val cached = cachedBytesForUri(resolved)
            if (cached <= 0L) complete = false else totalCached += cached
        }
        return CacheAudit(
            downloadId = downloadId,
            segmentCount = vod.segments.size,
            keyCount = keyUris.size,
            totalCachedBytes = totalCached,
            complete = complete,
        )
    }

    fun exportArchiveFromCache(
        postId: String,
        mediaId: String,
        downloadId: String,
        targetDir: File = archiveDir(postId, mediaId),
    ): VideoArchiveManifest {
        val download = requireNotNull(getDownload(downloadId)) { "Missing download $downloadId" }
        require(download.state == Download.STATE_COMPLETED) { "Download not completed: ${download.state}" }
        val (baseUri, vod) = resolveVodFromCache(download.request.uri)

        val parent = requireNotNull(targetDir.absoluteFile.parentFile).apply { mkdirs() }
        val staging = File(parent, ".partial-${UUID.randomUUID()}").apply { mkdirs() }
        try {
            val keys = mutableMapOf<String, SecretKeySpec>()
            val segmentEntries = mutableListOf<VideoArchiveFile>()
            var totalBytes = 0L

            vod.segments.forEachIndexed { index, segment ->
                val segUri = baseUri.resolve(segment.uri).toASCIIString()
                val cipher = segment.key?.let { info ->
                    val keyUri = baseUri.resolve(info.uri).toASCIIString()
                    val key = keys.getOrPut(keyUri) {
                        val keyBytes = readFromOfflineCache(Uri.parse(keyUri), maxBytes = 64)
                        try {
                            require(keyBytes.size == 16) { "Invalid AES-128 key size: ${keyBytes.size}" }
                            SecretKeySpec(keyBytes, "AES")
                        } finally {
                            keyBytes.fill(0)
                        }
                    }
                    val ivHex = info.iv ?: segment.sequence.toString(16).padStart(32, '0')
                    Cipher.getInstance("AES/CBC/PKCS5Padding").apply {
                        init(Cipher.DECRYPT_MODE, key, IvParameterSpec(ivHex.hexToByteArray()))
                    }
                }
                val segName = "$index.ts"
                val segFile = File(staging, segName)
                copyFromOfflineCache(Uri.parse(segUri), segFile, cipher)
                val size = segFile.length()
                require(ArticleArchiveVerifier.hasValidMpegTsHeader(segFile, size)) {
                    "Exported segment $segName is not valid MPEG-TS"
                }
                totalBytes += size
                segmentEntries.add(
                    VideoArchiveFile(
                        path = segName,
                        bytes = size,
                        sha256 = ArticleArchiveVerifier.sha256Hex(segFile),
                    )
                )
            }

            val playlistText = vod.localIndex()
            require("://" !in playlistText && "#EXT-X-KEY" !in playlistText) {
                "Offline playlist must not reference external URIs or keys"
            }
            val playlistBytes = playlistText.encodeToByteArray()
            val playlistFile = File(staging, VideoArchiveManifest.PLAYLIST_NAME)
            playlistFile.writeBytes(playlistBytes)

            val manifest = VideoArchiveManifest(
                postId = postId,
                mediaId = mediaId,
                downloadId = downloadId,
                playlist = VideoArchiveFile(
                    path = VideoArchiveManifest.PLAYLIST_NAME,
                    bytes = playlistBytes.size.toLong(),
                    sha256 = ArticleArchiveVerifier.sha256Hex(playlistBytes),
                ),
                segments = segmentEntries,
                totalBytes = totalBytes,
            ).also { it.validateStructure() }

            File(staging, ArticleArchiveVerifier.MANIFEST_NAME).writeText(manifest.encodeToJson())

            if (targetDir.exists()) {
                val backup = File(parent, ".old-${UUID.randomUUID()}")
                check(targetDir.renameTo(backup)) { "Failed to move old archive out of the way" }
                if (!staging.renameTo(targetDir)) {
                    backup.renameTo(targetDir)
                    error("Failed to publish archive to $targetDir")
                }
                backup.deleteRecursively()
            } else {
                check(staging.renameTo(targetDir)) { "Failed to publish archive to $targetDir" }
            }
            return manifest
        } finally {
            if (staging.exists()) staging.deleteRecursively()
        }
    }

    private fun resolveVodFromCache(rootUri: Uri): Pair<URI, HlsPlaylist.Vod> {
        var currentUri = URI(rootUri.toString())
        repeat(3) {
            val text = readFromOfflineCache(Uri.parse(currentUri.toASCIIString()), maxBytes = 2 shl 20).decodeToString()
            when (val parsed = HlsPlaylist.parse(text)) {
                is HlsPlaylist.Vod -> return currentUri to parsed
                is HlsPlaylist.Master -> {
                    val selected = parsed.variants.firstOrNull { variant ->
                        val resolved = currentUri.resolve(variant.uri).toASCIIString()
                        cachedBytesForUri(resolved) > 0L
                    } ?: error("No cached variant found in master playlist")
                    currentUri = currentUri.resolve(selected.uri)
                }
            }
        }
        error("Too many nested HLS playlists")
    }

    private fun cachedBytesForUri(uri: String): Long {
        val key = CacheKeyFactory.DEFAULT.buildCacheKey(DataSpec(Uri.parse(uri)))
        val contentLength = ContentMetadata.getContentLength(cache.getContentMetadata(key))
        if (contentLength <= 0L) return -1L
        val cached = cache.getCachedBytes(key, 0L, contentLength)
        return if (cached == contentLength) contentLength else -1L
    }

    private fun readFromOfflineCache(uri: Uri, maxBytes: Int): ByteArray {
        val ds = offlineCacheDataSourceFactory.createDataSource()
        val spec = DataSpec(uri)
        val out = ByteArrayOutputStream()
        try {
            ds.open(spec)
            val buffer = ByteArray(16_384)
            while (true) {
                val count = ds.read(buffer, 0, buffer.size)
                if (count < 0) break
                require(out.size() + count <= maxBytes) { "Cached item exceeds $maxBytes bytes" }
                out.write(buffer, 0, count)
            }
        } finally {
            ds.close()
        }
        return out.toByteArray()
    }

    private fun copyFromOfflineCache(uri: Uri, destination: File, cipher: Cipher?) {
        val ds = offlineCacheDataSourceFactory.createDataSource()
        val spec = DataSpec(uri)
        try {
            ds.open(spec)
            destination.outputStream().use { output ->
                val buffer = ByteArray(65_536)
                var totalRead = 0L
                while (true) {
                    val count = ds.read(buffer, 0, buffer.size)
                    if (count < 0) break
                    totalRead += count
                    if (cipher == null) {
                        output.write(buffer, 0, count)
                    } else {
                        cipher.update(buffer, 0, count)?.let { output.write(it) }
                    }
                }
                require(totalRead > 0L) { "Empty cached segment: $uri" }
                if (cipher != null) {
                    output.write(cipher.doFinal())
                }
            }
        } finally {
            ds.close()
        }
    }

    private fun <T> onMainSync(block: () -> T): T {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            return block()
        }
        val result = AtomicReference<Result<T>>()
        val latch = CountDownLatch(1)
        mainHandler.post {
            result.set(runCatching(block))
            latch.countDown()
        }
        latch.await()
        return result.get().getOrThrow()
    }

    private class OfflineOnlyDataSource : BaseDataSource(false) {
        override fun open(dataSpec: DataSpec): Long {
            throw IOException("Network disabled for offline cache read")
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
            throw IOException("Network disabled for offline cache read")

        override fun getUri(): Uri? = null

        override fun close() = Unit
    }

    companion object {
        const val STOP_REASON_USER_PAUSED = 1
        const val STOP_REASON_FGS_TIMEOUT = 2
        private val DEFAULT_ALLOWED_HOSTS = setOf(
            "hls.ohjzmm.cn",
            "tx-vv.doudou520.online",
            "mts.hhjd.mobi",
        )

        @Volatile
        private var instance: ArticleDownloadStore? = null

        fun get(context: Context): ArticleDownloadStore =
            instance ?: synchronized(this) {
                instance ?: ArticleDownloadStore(context.applicationContext).also { instance = it }
            }

        fun downloadId(postId: String, mediaId: String): String = "$postId:$mediaId"

        fun stateName(state: Int): String = when (state) {
            Download.STATE_QUEUED -> "STATE_QUEUED"
            Download.STATE_STOPPED -> "STATE_STOPPED"
            Download.STATE_DOWNLOADING -> "STATE_DOWNLOADING"
            Download.STATE_COMPLETED -> "STATE_COMPLETED"
            Download.STATE_FAILED -> "STATE_FAILED"
            Download.STATE_REMOVING -> "STATE_REMOVING"
            Download.STATE_RESTARTING -> "STATE_RESTARTING"
            else -> "STATE_$state"
        }
    }
}
