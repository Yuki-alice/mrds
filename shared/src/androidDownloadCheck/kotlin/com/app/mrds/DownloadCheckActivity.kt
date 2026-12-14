package com.app.mrds

import android.net.ConnectivityManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.Player
import androidx.room3.Room
import com.app.mrds.core.database.MrdsDatabase
import com.app.mrds.core.database.createMrdsDatabase
import com.app.mrds.core.media.ArticleArchiveVerifier
import com.app.mrds.core.media.ArticleDownloadStore
import com.app.mrds.core.media.ArticlePlayback
import com.app.mrds.core.parser.ContentBlock
import com.app.mrds.core.parser.DetailParser
import com.app.mrds.core.ui.theme.MrdsTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.Interceptor
import okhttp3.MediaType
import okhttp3.ResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.ForwardingSource
import okio.buffer
import org.openani.mediamp.MediaStatus
import org.openani.mediamp.compose.MediampPlayerSurface
import org.openani.mediamp.exoplayer.ExoPlayerMediampPlayer
import java.io.File
import java.net.URL
import javax.net.ssl.HttpsURLConnection

private const val TAG = "MrdsDownload"
private val ALLOWED_MEDIA_HOSTS = setOf("hls.ohjzmm.cn", "tx-vv.doudou520.online", "mts.hhjd.mobi")

/**
 * Opt-in emulator verification activity for Media3 DownloadService, resume, background FGS,
 * archive integrity, and offline cold-start replay.
 */
class DownloadCheckActivity : ComponentActivity() {
    private lateinit var store: ArticleDownloadStore
    private var currentDownloadId: String? = null
    private var currentMode: String = "download"

    private var activePlayer by mutableStateOf<ExoPlayerMediampPlayer?>(null)
    private var statusText by mutableStateOf("初始化中")
    private var checkpointMs by mutableLongStateOf(0L)
    private var downloadStateText by mutableStateOf("NONE")
    private var downloadBytes by mutableLongStateOf(0L)
    private var downloadPercent by mutableStateOf("0%")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        store = ArticleDownloadStore.get(applicationContext)

        val mode = intent.getStringExtra("mode") ?: "download"
        currentMode = mode
        val paceKbps = intent.getIntExtra("paceKbps", 0)
        val autoPauseAfterSegments = intent.getIntExtra("autoPauseAfterSegments", 0)

        var onStartDownload: () -> Unit = {}
        var onPauseDownload: () -> Unit = {}
        var onResumeDownload: () -> Unit = {}
        var onExportArchive: () -> Unit = {}

        setContent {
            MrdsTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.safeDrawingPadding().padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("火箭发射 · 8316 · $mode", style = MaterialTheme.typography.headlineSmall)
                        if (mode == "download") {
                            Text("下载状态: $downloadStateText  ·  $downloadPercent  ·  $downloadBytes B")
                            Text(statusText)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onStartDownload() },
                                    modifier = Modifier.weight(1f).reportBounds("btn_start"),
                                ) { Text("开始下载") }
                                Button(
                                    onClick = { onPauseDownload() },
                                    modifier = Modifier.weight(1f).reportBounds("btn_pause"),
                                ) { Text("暂停") }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onResumeDownload() },
                                    modifier = Modifier.weight(1f).reportBounds("btn_resume"),
                                ) { Text("继续") }
                                Button(
                                    onClick = { onExportArchive() },
                                    modifier = Modifier.weight(1f).reportBounds("btn_export"),
                                ) { Text("导出校验") }
                            }
                        } else {
                            activePlayer?.let { PlaybackControls(it) } ?: Text(statusText)
                            Text("Room · 已保存 $checkpointMs ms")
                        }
                    }
                }
            }
        }

        lifecycleScope.launch {
            try {
                val (articleUrl, videoId) = withContext(Dispatchers.IO) {
                    File(filesDir, "article").readLines()
                }
                val downloadId = ArticleDownloadStore.downloadId("8316", videoId)
                currentDownloadId = downloadId
                val online = getSystemService(ConnectivityManager::class.java).activeNetwork != null
                Log.i(TAG, "open mode=$mode network=$online")

                if (mode == "download") {
                    store.resetTelemetry()
                    store.extraInterceptor = if (paceKbps > 0) pacingInterceptor(paceKbps) else null
                    store.onTsSegmentEnded = if (autoPauseAfterSegments > 0) {
                        { _, count ->
                            if (count >= autoPauseAfterSegments) {
                                store.onTsSegmentEnded = null
                                Handler(Looper.getMainLooper()).postDelayed({
                                    store.pause(downloadId, foreground = false)
                                }, 150L)
                            }
                        }
                    } else {
                        null
                    }

                    val initial = store.snapshot(downloadId)
                    Log.i(
                        TAG,
                        "init exists=${initial != null} state=${initial?.stateName ?: "NONE"} " +
                            "bytes=${initial?.bytesDownloaded ?: 0} stop=${initial?.stopReason ?: 0}",
                    )

                    val resolvedUri = withContext(Dispatchers.IO) {
                        resolveVideo(articleUrl, videoId)
                    }
                    ALLOWED_MEDIA_HOSTS.forEach { store.allowHost(it) }
                    statusText = "就绪"

                    onStartDownload = {
                        store.enqueueHls("8316", videoId, resolvedUri, foreground = true)
                        statusText = "已入队下载"
                    }
                    onPauseDownload = {
                        store.pause(downloadId, foreground = false)
                        statusText = "已暂停"
                    }
                    onResumeDownload = {
                        store.resume(downloadId, foreground = true)
                        statusText = "已恢复下载"
                    }
                    onExportArchive = {
                        lifecycleScope.launch(Dispatchers.IO) {
                            runExportAndTamperCheck(videoId, downloadId)
                        }
                    }

                    while (isActive) {
                        val snap = store.snapshot(downloadId)
                        val tele = store.telemetrySnapshot()
                        if (snap != null) {
                            downloadStateText = snap.stateName
                            downloadBytes = snap.bytesDownloaded
                            downloadPercent = if (snap.percentDownloaded >= 0f) {
                                "%.1f%%".format(snap.percentDownloaded)
                            } else {
                                "..."
                            }
                            Log.i(
                                TAG,
                                "dl state=${snap.stateName} bytes=${snap.bytesDownloaded} " +
                                    "pct=${"%.1f".format(snap.percentDownloaded)} stop=${snap.stopReason} " +
                                    "fail=${snap.failureReason} netBytes=${tele.bytesTransferred} " +
                                    "tsFetched=${tele.tsStartedNames.joinToString(",")} " +
                                    "tsEnded=${tele.tsEndedNames.joinToString(",")}",
                            )
                        }
                        delay(250)
                    }
                } else {
                    runPlaybackMode(mode, videoId, downloadId)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                statusText = "失败: ${e.javaClass.simpleName}"
                Log.e(TAG, "failure " + generateSequence<Throwable>(e) { it.cause }.joinToString { "${it.javaClass.simpleName}:${it.message}" })
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (currentMode == "download") {
            Log.i(TAG, "activity state=STARTED")
        }
    }

    override fun onStop() {
        super.onStop()
        if (currentMode == "download") {
            val snap = currentDownloadId?.let { store.snapshot(it) }
            Log.i(
                TAG,
                "activity state=STOPPED bytes=${snap?.bytesDownloaded ?: 0} dlState=${snap?.stateName ?: "NONE"}",
            )
        }
    }

    override fun onDestroy() {
        if (currentMode == "download") {
            store.onTsSegmentEnded = null
            store.extraInterceptor = null
        }
        super.onDestroy()
    }

    private suspend fun runExportAndTamperCheck(videoId: String, downloadId: String) {
        try {
            val audit = store.verifyCachedHls(downloadId)
            Log.i(
                TAG,
                "cache_audit complete=${audit.complete} segments=${audit.segmentCount} " +
                    "keys=${audit.keyCount} bytes=${audit.totalCachedBytes}",
            )
            require(audit.complete) { "Media3 cache audit incomplete" }

            val netBefore = store.telemetrySnapshot().bytesTransferred
            val archiveDir = store.archiveDir("8316", videoId)
            val manifest = store.exportArchiveFromCache("8316", videoId, downloadId, archiveDir)
            val netAfter = store.telemetrySnapshot().bytesTransferred
            val netDelta = netAfter - netBefore
            val verifyRes = ArticleArchiveVerifier.verify(archiveDir)
            Log.i(
                TAG,
                "export_done valid=${verifyRes.valid} segments=${manifest.segments.size} " +
                    "bytes=${manifest.totalBytes} netDelta=$netDelta",
            )
            require(verifyRes.valid && netDelta == 0L)

            val corruptDir = File(cacheDir, "tamper-corrupt").apply { deleteRecursively(); mkdirs() }
            archiveDir.copyRecursively(corruptDir, overwrite = true)
            val seg0 = File(corruptDir, "0.ts")
            val segBytes = seg0.readBytes()
            segBytes[10] = (segBytes[10].toInt() xor 0xFF).toByte()
            seg0.writeBytes(segBytes)
            val corruptRes = ArticleArchiveVerifier.verify(corruptDir)

            val missingDir = File(cacheDir, "tamper-missing").apply { deleteRecursively(); mkdirs() }
            archiveDir.copyRecursively(missingDir, overwrite = true)
            check(File(missingDir, "1.ts").delete())
            val missingRes = ArticleArchiveVerifier.verify(missingDir)

            cacheDir.listFiles()?.forEach { it.deleteRecursively() }
            val wipeRes = ArticleArchiveVerifier.verify(archiveDir)

            Log.i(
                TAG,
                "tamper_check corruptDetected=${!corruptRes.valid && "0.ts" in corruptRes.corruptedFiles} " +
                    "missingDetected=${!missingRes.valid && "1.ts" in missingRes.missingFiles} " +
                    "cacheWipeIntact=${wipeRes.valid}",
            )
            withContext(Dispatchers.Main) {
                statusText = "归档校验通过 (${manifest.segments.size} 分片)"
            }
        } catch (e: Exception) {
            Log.e(TAG, "failure " + generateSequence<Throwable>(e) { it.cause }.joinToString { "${it.javaClass.simpleName}:${it.message}" })
        }
    }

    private suspend fun runPlaybackMode(mode: String, videoId: String, downloadId: String) {
        val db = createMrdsDatabase(Room.databaseBuilder<MrdsDatabase>(applicationContext, "check.db"))
        try {
            val uri: String
            val playback: ArticlePlayback
            when (mode) {
                "play_cache" -> {
                    val download = requireNotNull(store.getDownload(downloadId)) { "No Media3 download for $downloadId" }
                    uri = download.request.uri.toString()
                    playback = ArticlePlayback(applicationContext, db.playback()) { ctx ->
                        store.createCachePlaybackPlayer(ctx, lifecycleScope.coroutineContext, downloadId)
                    }
                }
                "play_archive" -> {
                    val archiveDir = store.archiveDir("8316", videoId)
                    val check = withContext(Dispatchers.IO) { ArticleArchiveVerifier.verify(archiveDir) }
                    Log.i(
                        TAG,
                        "archive_check valid=${check.valid} segments=${check.manifest?.segments?.size ?: 0} " +
                            "bytes=${check.manifest?.totalBytes ?: 0}",
                    )
                    require(check.valid) { "Archive verification failed: ${check.error}" }
                    uri = File(archiveDir, "index.m3u8").toURI().toString()
                    playback = ArticlePlayback(applicationContext, db.playback())
                }
                else -> error("Unsupported mode: $mode")
            }

            repeatOnLifecycle(Lifecycle.State.STARTED) {
                val saved = db.playback().find("8316", videoId)
                Log.i(TAG, "start saved=${saved?.positionMs} intent=${saved?.playWhenReady}")
                try {
                    playback.withPlayer("8316", videoId, uri, configure = { player ->
                        val exo = (player as ExoPlayerMediampPlayer).impl
                        exo.volume = 0f
                        val surfaceReady = CompletableDeferred<Unit>()
                        exo.addListener(object : Player.Listener {
                            override fun onSurfaceSizeChanged(width: Int, height: Int) {
                                if (width > 0 && height > 0) surfaceReady.complete(Unit)
                            }

                            override fun onRenderedFirstFrame() {
                                Log.i(TAG, "frame pos=${exo.currentPosition}")
                            }
                        })
                        activePlayer = player
                        withTimeout(10_000) { surfaceReady.await() }
                    }) { player ->
                        val exo = (player as ExoPlayerMediampPlayer).impl
                        while (isActive) {
                            val state = player.state.value
                            check(state.mediaStatus !is MediaStatus.Error)
                            checkpointMs = db.playback().find("8316", videoId)?.positionMs ?: 0L
                            Log.i(
                                TAG,
                                "tick pos=${exo.currentPosition} play=${exo.isPlaying} " +
                                    "intent=${state.playWhenReady} native=${exo.playbackState} " +
                                    "width=${exo.videoSize.width} height=${exo.videoSize.height} saved=$checkpointMs",
                            )
                            delay(350)
                        }
                    }
                } finally {
                    activePlayer = null
                    withContext(NonCancellable) {
                        val row = db.playback().find("8316", videoId)
                        Log.i(TAG, "released saved=${row?.positionMs} intent=${row?.playWhenReady}")
                    }
                }
            }
        } finally {
            db.close()
        }
    }

    private fun resolveVideo(article: String, id: String): String {
        val url = URL(article)
        require(url.protocol == "https" && url.path == "/archives/8316/")
        val connection = url.openConnection() as HttpsURLConnection
        val html = try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 10_000
            connection.readTimeout = 20_000
            require(connection.responseCode == 200)
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
        val post = DetailParser.parse(html, article)
        require(post.id == "8316" && "火箭" in post.title)
        val video = post.blocks.filterIsInstance<ContentBlock.Video>().single { it.id == id }
        val media = video.sources.first { it.type == "hls" && it.quality == "h264" }.url
        require(URL(media).run { protocol == "https" && host in ALLOWED_MEDIA_HOSTS })
        Log.i(TAG, "article=8316 matched=true quality=h264")
        return media
    }

    private fun pacingInterceptor(kbps: Int): Interceptor = Interceptor { chain ->
        val response = chain.proceed(chain.request())
        val path = chain.request().url.encodedPath
        if (!path.endsWith(".ts")) return@Interceptor response
        val body = response.body
        val bytesPerSec = (kbps * 1000L) / 8L
        val pacedBody = object : ResponseBody() {
            override fun contentType(): MediaType? = body.contentType()
            override fun contentLength(): Long = body.contentLength()
            override fun source(): BufferedSource {
                val delegate = body.source()
                return object : ForwardingSource(delegate) {
                    private val startNs = System.nanoTime()
                    private var totalRead = 0L

                    override fun read(sink: Buffer, byteCount: Long): Long {
                        val count = super.read(sink, minOf(byteCount, 16_384L))
                        if (count > 0L && bytesPerSec > 0L) {
                            totalRead += count
                            val expectedNs = (totalRead * 1_000_000_000L) / bytesPerSec
                            val elapsedNs = System.nanoTime() - startNs
                            val sleepMs = (expectedNs - elapsedNs) / 1_000_000L
                            if (sleepMs > 0L) {
                                try {
                                    Thread.sleep(minOf(sleepMs, 250L))
                                } catch (e: InterruptedException) {
                                    Thread.currentThread().interrupt()
                                    throw java.io.InterruptedIOException("Interrupted during pacing")
                                }
                            }
                        }
                        return count
                    }
                }.buffer()
            }
        }
        response.newBuilder().body(pacedBody).build()
    }
}

@Composable
private fun Modifier.reportBounds(name: String): Modifier {
    var previous by remember { mutableStateOf<Rect?>(null) }
    return onGloballyPositioned {
        val bounds = it.boundsInWindow()
        if (previous != bounds) {
            previous = bounds
            Log.i(TAG, "$name x=${bounds.center.x.toInt()} y=${bounds.center.y.toInt()} w=${bounds.width.toInt()}")
        }
    }
}

@Composable
private fun PlaybackControls(player: ExoPlayerMediampPlayer) {
    val position by player.currentPositionMillis.collectAsState()
    val properties by player.mediaProperties.collectAsState()
    val state by player.state.collectAsState()
    val duration = properties?.durationMillis?.takeIf { it > 0 } ?: 1L
    var drag by remember(player) { mutableStateOf<Float?>(null) }
    var moves by remember(player) { mutableIntStateOf(0) }

    MediampPlayerSurface(player, Modifier.fillMaxWidth().aspectRatio(852f / 480).reportBounds("video"))
    Text("${drag?.toLong() ?: position} / $duration ms")
    val slider = remember(player, duration) { SliderState(trackRange = 0f..duration.toFloat()) }
    LaunchedEffect(slider, position, drag) { slider.value = drag ?: position.toFloat() }
    Slider(
        state = slider,
        modifier = Modifier.fillMaxWidth().reportBounds("slider"),
        onValueChange = { drag = it; moves++ },
        onValueChangeFinished = {
            drag?.let {
                Log.i(TAG, "drag target=${it.toLong()} moves=$moves")
                player.seekTo(it.toLong())
            }
            drag = null
            moves = 0
        },
    )
    Button(
        onClick = { if (player.state.value.playWhenReady) player.pause() else player.play() },
        modifier = Modifier.fillMaxWidth().reportBounds("button"),
    ) { Text(if (state.playWhenReady) "暂停" else "播放") }
}
