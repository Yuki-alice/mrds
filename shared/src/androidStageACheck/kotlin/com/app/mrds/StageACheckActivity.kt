package com.app.mrds

import android.os.Bundle
import android.os.Debug
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import androidx.media3.exoplayer.offline.Download
import coil3.decode.DataSource
import coil3.request.CachePolicy
import coil3.request.SuccessResult
import com.app.mrds.core.media.ArchiveExporter
import com.app.mrds.core.media.ArticleDownloadStore
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.media.InsufficientStorageException
import com.app.mrds.core.network.AndroidNetworkMonitor
import com.app.mrds.core.network.FileOriginCache
import com.app.mrds.core.network.SiteDirectory
import com.app.mrds.core.parser.ContentBlock
import com.app.mrds.core.parser.ListParser
import com.app.mrds.core.parser.PageParsers
import com.app.mrds.core.ui.component.ArticleZoomImage
import com.app.mrds.core.ui.component.rememberArticleZoomState
import com.app.mrds.core.ui.theme.MrdsTheme
import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.ByteString.Companion.toByteString
import okio.Path.Companion.toPath
import java.io.BufferedInputStream
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

private const val TAG = "MrdsStageA"

class StageACheckActivity : ComponentActivity() {
    private var statusText by mutableStateOf("初始化中")
    private var networkText by mutableStateOf("")
    private var tallImageUrl by mutableStateOf<String?>(null)
    private var tallLoader by mutableStateOf<ArticleImageLoader?>(null)
    private var networkMonitor: AndroidNetworkMonitor? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val mode = intent.getStringExtra("mode") ?: "network"
        val offline = intent.getBooleanExtra("offline", false)

        var onDiscover: () -> Unit = {}
        var onStaleRecover: () -> Unit = {}
        var onExportTallImage: () -> Unit = {}

        setContent {
            MrdsTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.safeDrawingPadding().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("Stage A · $mode", style = MaterialTheme.typography.headlineSmall)
                        if (networkText.isNotEmpty()) Text(networkText)
                        Text(statusText)
                        when (mode) {
                            "network" -> {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { onDiscover() },
                                        modifier = Modifier.weight(1f).reportBounds("btn_discover"),
                                    ) { Text("发现与读取") }
                                    Button(
                                        onClick = { onStaleRecover() },
                                        modifier = Modifier.weight(1f).reportBounds("btn_stale_recover"),
                                    ) { Text("失效缓存恢复") }
                                }
                            }
                            "tall_image" -> {
                                Button(
                                    onClick = { onExportTallImage() },
                                    modifier = Modifier.fillMaxWidth().reportBounds("btn_export_img"),
                                ) { Text("FileKit 导出原图") }
                                val url = tallImageUrl
                                val loader = tallLoader
                                if (url != null && loader != null) {
                                    val zoomState = rememberArticleZoomState(loader)
                                    LaunchedEffect(zoomState, url) {
                                        var readyLogged = false
                                        var lastKey = ""
                                        while (isActive) {
                                            val info = zoomState.subsampling.imageInfo
                                            val ready = zoomState.subsampling.ready
                                            val maxScale = zoomState.zoomable.maxScale
                                            if (!readyLogged && ready && info != null && maxScale > 1f) {
                                                readyLogged = true
                                                Log.i(
                                                    TAG,
                                                    "tall_ready w=${info.width} h=${info.height} " +
                                                        "maxScale=${"%.2f".format(maxScale)} ready=true",
                                                )
                                            }
                                            val scale = zoomState.zoomable.transform.scaleX
                                            val offset = zoomState.zoomable.transform.offset
                                            val tiles = zoomState.subsampling.foregroundTiles.count { it.tileImage != null }
                                            val sample = zoomState.subsampling.sampleSize
                                            val key = "${scale.roundToInt()}|${offset.x.toInt() / 20}|${offset.y.toInt() / 20}|$tiles|$sample"
                                            if (readyLogged && key != lastKey) {
                                                lastKey = key
                                                val rt = Runtime.getRuntime()
                                                val javaMb = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024)
                                                val nativeMb = Debug.getNativeHeapAllocatedSize() / (1024 * 1024)
                                                Log.i(
                                                    TAG,
                                                    "tall_state scale=${"%.2f".format(scale)} " +
                                                        "offsetX=${offset.x.toInt()} offsetY=${offset.y.toInt()} " +
                                                        "tiles=$tiles sample=$sample javaMb=$javaMb nativeMb=$nativeMb",
                                                )
                                            }
                                            delay(250)
                                        }
                                    }
                                    Box(Modifier.weight(1f).fillMaxWidth().reportBounds("image")) {
                                        ArticleZoomImage(
                                            address = url,
                                            loader = loader,
                                            contentDescription = "tall",
                                            modifier = Modifier.fillMaxSize(),
                                            previewSize = 384,
                                            zoomState = zoomState,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        when (mode) {
            "network" -> setupNetworkMode(
                setDiscover = { onDiscover = it },
                setStaleRecover = { onStaleRecover = it },
            )
            "tall_image" -> setupTallImageMode(
                offline = offline,
                setExport = { onExportTallImage = it },
            )
            "mp4_edge" -> setupMp4EdgeMode()
        }
    }

    private fun setupNetworkMode(
        setDiscover: (() -> Unit) -> Unit,
        setStaleRecover: (() -> Unit) -> Unit,
    ) {
        val monitor = AndroidNetworkMonitor(applicationContext)
        networkMonitor = monitor
        monitor.start()
        lifecycleScope.launch {
            monitor.state.collect { state ->
                networkText = "网络: connected=${state.connected} kind=${state.kind} gen=${state.generation}"
                Log.i(TAG, "net connected=${state.connected} kind=${state.kind} gen=${state.generation}")
            }
        }
        val cacheFile = File(filesDir, "site-origin.txt")
        val site = SiteDirectory(
            cache = FileOriginCache(cacheFile),
            networkMonitor = monitor,
        )
        statusText = "就绪"
        Log.i(TAG, "open mode=network")

        setDiscover {
            lifecycleScope.launch(Dispatchers.IO) {
                try {
                    val (cats, posts) = site.get("/") { html, url ->
                        PageParsers.parseCategories(html).size to ListParser.parse(html, url).items.size
                    }
                    val article = site.article("8316")
                    require(cats > 0 && posts > 0 && article.post.id == "8316" && "火箭" in article.post.title)
                    Log.i(
                        TAG,
                        "discover ok=true host=${article.host} categories=$cats posts=$posts " +
                            "article8316=true lines=${site.lines.size}",
                    )
                    withContext(Dispatchers.Main) {
                        statusText = "发现成功: ${article.host} ($cats 分类, $posts 帖)"
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "failure discover: ${e.javaClass.simpleName}:${e.message}")
                }
            }
        }

        setStaleRecover {
            lifecycleScope.launch(Dispatchers.IO) {
                try {
                    cacheFile.writeText("https://retired-invalid.mrds.invalid")
                    SiteDirectory(
                        cache = FileOriginCache(cacheFile),
                        refreshAfterMs = 0L,
                        networkMonitor = monitor,
                    ).use { recoveredSite ->
                        val article = recoveredSite.article("8316")
                        require(article.post.id == "8316" && "火箭" in article.post.title)
                        val cachedOrigin = cacheFile.readText().trim()
                        require(cachedOrigin == "https://${article.host}")
                        Log.i(TAG, "stale_recover ok=true host=${article.host} article8316=true")
                        withContext(Dispatchers.Main) {
                            statusText = "失效恢复: ${article.host}"
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "failure stale_recover: ${e.javaClass.simpleName}:${e.message}")
                }
            }
        }
    }

    private fun setupTallImageMode(
        offline: Boolean,
        setExport: (() -> Unit) -> Unit,
    ) {
        val cacheDirPath = File(filesDir, "tall-image-cache").apply { mkdirs() }.absolutePath.toPath()
        val loader = ArticleImageLoader(applicationContext, cacheDirectory = cacheDirPath)
        tallLoader = loader
        val urlFile = File(filesDir, "tall_image_url.txt")

        Log.i(TAG, "open mode=tall_image offline=$offline")
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val imageUrl = if (offline) {
                    urlFile.readText().trim().also { require(it.isNotBlank()) }
                } else {
                    SiteDirectory(FileOriginCache(File(filesDir, "site-origin.txt"))).use { site ->
                        val post = site.article("46368").post
                        require("警方通报" in post.title)
                        val img = post.blocks.filterIsInstance<ContentBlock.Image>()[1].url
                        urlFile.writeText(img)
                        img
                    }
                }
                if (offline) {
                    val req = loader.request(imageUrl, 384).newBuilder()
                        .networkCachePolicy(CachePolicy.DISABLED)
                        .build()
                    val res = loader.coil.execute(req) as SuccessResult
                    require(res.dataSource == DataSource.DISK)
                    Log.i(TAG, "tall_offline_cache source=${res.dataSource}")
                }
                withContext(Dispatchers.Main) {
                    tallImageUrl = imageUrl
                    statusText = if (offline) "离线长图已挂载" else "在线长图已挂载"
                }

                setExport {
                    lifecycleScope.launch(Dispatchers.IO) {
                        try {
                            val req = loader.request(imageUrl, 384).newBuilder()
                                .networkCachePolicy(CachePolicy.DISABLED)
                                .build()
                            val res = loader.coil.execute(req) as SuccessResult
                            val raw = loader.original(res)
                            val exportDir = File(filesDir, "filekit-exports").apply { mkdirs() }
                            val srcFile = File(exportDir, "source-46368.jpg").apply { writeBytes(raw) }
                            val dstFile = File(exportDir, "exported-46368.jpg")
                            val exported = ArchiveExporter.exportFile(PlatformFile(srcFile), PlatformFile(dstFile))
                            require(ArchiveExporter.verifyExport(PlatformFile(srcFile), PlatformFile(dstFile)))

                            val occupiedDir = File(exportDir, "bad-dir").apply { mkdirs() }
                            var failedSafely = false
                            try {
                                ArchiveExporter.exportFile(PlatformFile(srcFile), PlatformFile(occupiedDir))
                            } catch (_: Exception) {
                                failedSafely = true
                            }
                            val sourceIntact = failedSafely &&
                                srcFile.readBytes().toByteString().sha256().hex() == exported.sha256
                            Log.i(
                                TAG,
                                "filekit_img ok=true bytes=${exported.bytes} sha256=${exported.sha256} " +
                                    "sourceIntact=$sourceIntact",
                            )
                            withContext(Dispatchers.Main) {
                                statusText = "FileKit 导出成功 (${exported.bytes} B)"
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.e(TAG, "failure filekit_img: ${e.javaClass.simpleName}:${e.message}")
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "failure tall_image: ${e.javaClass.simpleName}:${e.message}")
            }
        }
    }

    private fun setupMp4EdgeMode() {
        Log.i(TAG, "open mode=mp4_edge")
        lifecycleScope.launch(Dispatchers.IO) {
            val store = ArticleDownloadStore.get(applicationContext)
            store.allowLoopbackForVerification = true
            val payload = ByteArray(1024 * 1024) { ((it * 29 + 7) and 0xFF).toByte() }.apply {
                this[0] = 0; this[1] = 0; this[2] = 0; this[3] = 24
                this[4] = 'f'.code.toByte(); this[5] = 't'.code.toByte(); this[6] = 'y'.code.toByte(); this[7] = 'p'.code.toByte()
            }
            val expectedSha = MessageDigest.getInstance("SHA-256").digest(payload).joinToString("") { "%02x".format(it) }

            val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
            val v1FirstServed = AtomicBoolean(false)
            val rangeOffsetSeen = AtomicLong(-1L)

            val serverJob = launch(Dispatchers.IO) {
                while (isActive) {
                    val socket = try {
                        server.accept()
                    } catch (_: Exception) {
                        break
                    }
                    launch(Dispatchers.IO) {
                        socket.use { s ->
                            val input = BufferedInputStream(s.getInputStream())
                            val headerLines = mutableListOf<String>()
                            val lineBuf = StringBuilder()
                            while (true) {
                                val ch = input.read()
                                if (ch < 0) break
                                if (ch == '\n'.code) {
                                    val line = lineBuf.toString().trimEnd('\r')
                                    lineBuf.clear()
                                    if (line.isEmpty()) break
                                    headerLines += line
                                } else {
                                    lineBuf.append(ch.toChar())
                                }
                            }
                            val reqLine = headerLines.firstOrNull().orEmpty()
                            val rangeHeader = headerLines.firstOrNull { it.startsWith("Range:", ignoreCase = true) }
                            val out = s.getOutputStream()
                            if ("token=v1" in reqLine) {
                                if (v1FirstServed.compareAndSet(false, true)) {
                                    val resp = "HTTP/1.1 200 OK\r\nContent-Length: ${payload.size}\r\nAccept-Ranges: bytes\r\nConnection: close\r\n\r\n"
                                    out.write(resp.encodeToByteArray())
                                    out.write(payload, 0, payload.size / 2)
                                    out.flush()
                                } else {
                                    out.write("HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".encodeToByteArray())
                                    out.flush()
                                }
                            } else if ("token=v2" in reqLine) {
                                val start = rangeHeader?.substringAfter("bytes=")?.substringBefore("-")?.trim()?.toIntOrNull() ?: 0
                                if (start > 0) {
                                    rangeOffsetSeen.set(start.toLong())
                                    val rem = payload.size - start
                                    val resp = "HTTP/1.1 206 Partial Content\r\nContent-Range: bytes $start-${payload.size - 1}/${payload.size}\r\nContent-Length: $rem\r\nConnection: close\r\n\r\n"
                                    out.write(resp.encodeToByteArray())
                                    out.write(payload, start, rem)
                                    out.flush()
                                } else {
                                    val resp = "HTTP/1.1 200 OK\r\nContent-Length: ${payload.size}\r\nAccept-Ranges: bytes\r\nConnection: close\r\n\r\n"
                                    out.write(resp.encodeToByteArray())
                                    out.write(payload)
                                    out.flush()
                                }
                            } else {
                                out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".encodeToByteArray())
                                out.flush()
                            }
                        }
                    }
                }
            }

            try {
                val base = "http://127.0.0.1:${server.localPort}/video.mp4"
                val downloadId = store.enqueueMp4("8316", "mp4edge", "$base?token=v1", foreground = true)
                var failed = false
                for (attempt in 0 until 80) {
                    val snap = store.snapshot(downloadId)
                    if (snap?.state == Download.STATE_FAILED) {
                        failed = true
                        break
                    }
                    delay(200)
                }
                check(failed) { "Expected STATE_FAILED on expired v1 URL" }

                store.refreshDownloadUri("8316", "mp4edge", "$base?token=v2", isMp4 = true, foreground = true)
                var completed = false
                for (attempt in 0 until 80) {
                    val snap = store.snapshot(downloadId)
                    if (snap?.state == Download.STATE_COMPLETED) {
                        completed = true
                        break
                    }
                    delay(200)
                }
                check(completed) { "Expected STATE_COMPLETED after refresh" }
                val observedRange = rangeOffsetSeen.get()
                check(observedRange > 0L) { "Expected HTTP Range resume offset > 0, got $observedRange" }

                val exportedMp4 = File(filesDir, "mp4-edge/video.mp4")
                val archiveFile = store.exportMp4FromCache("8316", "mp4edge", downloadId, exportedMp4)
                val shaMatch = archiveFile.sha256 == expectedSha && archiveFile.bytes == payload.size.toLong()

                val filekitOut = File(filesDir, "mp4-edge/exported-via-filekit.mp4")
                val fkRes = ArchiveExporter.exportFile(PlatformFile(exportedMp4), PlatformFile(filekitOut))
                val filekitMatch = fkRes.sha256 == expectedSha && ArchiveExporter.verifyExport(PlatformFile(exportedMp4), PlatformFile(filekitOut))

                var diskGuard = false
                try {
                    store.ensureDiskSpace(Long.MAX_VALUE)
                } catch (_: InsufficientStorageException) {
                    diskGuard = true
                }
                check(shaMatch && filekitMatch && diskGuard)

                Log.i(
                    TAG,
                    "mp4_edge ok=true rangeOffset=$observedRange exportedBytes=${archiveFile.bytes} " +
                        "shaMatch=$shaMatch filekitMatch=$filekitMatch diskGuard=$diskGuard",
                )
                withContext(Dispatchers.Main) {
                    statusText = "MP4 续传与归档验证通过 (offset=$observedRange)"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "failure mp4_edge: ${e.javaClass.simpleName}:${e.message}")
            } finally {
                server.close()
                serverJob.cancel()
                store.allowLoopbackForVerification = false
            }
        }
    }

    override fun onDestroy() {
        networkMonitor?.close()
        tallLoader?.close()
        super.onDestroy()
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
