package com.app.mrds.core

import androidx.compose.ui.graphics.asComposeImageBitmap
import coil3.PlatformContext
import coil3.decode.DataSource
import coil3.request.CachePolicy
import coil3.request.SuccessResult
import coil3.toBitmap
import com.app.mrds.core.media.ArticleImage
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.media.HlsPlaylist
import com.app.mrds.core.media.MediaStore
import com.app.mrds.core.network.FileOriginCache
import com.app.mrds.core.network.SiteDirectory
import com.app.mrds.core.network.origin
import com.app.mrds.core.parser.ContentBlock
import com.github.panpf.zoomimage.compose.subsampling.asComposeBitmap
import com.github.panpf.zoomimage.subsampling.internal.createTileDecoder
import com.github.panpf.zoomimage.util.IntRectCompat
import com.github.panpf.zoomimage.util.IntSizeCompat
import com.github.panpf.zoomimage.util.Logger
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toPath
import java.awt.image.BufferedImage
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

internal val newsMediaOrigins = setOf("https://hls.ohjzmm.cn", "https://tx-vv.doudou520.online", "https://mts.hhjd.mobi")

/** Opt-in only. Fixed public news articles. */
class LiveArticleTest {
    private val root = Files.createDirectories(Path.of(System.getProperty("mrds.articleDir")))
    private val allowed = newsMediaOrigins

    private suspend fun load() = SiteDirectory(FileOriginCache(root.resolve("last-origin"))).use {
        it.article("8316").also { article ->
            require("火箭" in article.post.title)
            println("articleHost=" + article.host)
        }
    }

    @Test
    fun renderNewsImages() = runBlocking {
        val images = load().post.blocks.filterIsInstance<ContentBlock.Image>()
        assertEquals(2, images.size)
        val dir = Files.createTempDirectory(root, "images-")
        // Reference JPEGs previously rendered by the website. No browser or local samples required.
        val expected = listOf(
            "dcf0582ab7922dec2e18e451ae94c21062b700ed9d559761cac57555ff50678a",
            "34d0e68dcf7d503d95b3e1f03e70403ee1ebf758e30196f23a5218e9c40c16fc",
        )
        val cache = dir.resolve("cache").toString().toPath()
        ArticleImageLoader(PlatformContext.INSTANCE, cacheDirectory = cache).use { loader ->
            for ((i, image) in images.withIndex()) {
                val picture = loader.load(image.url)
                assertEquals(DataSource.NETWORK, picture.dataSource)
                assertEquals(DataSource.MEMORY_CACHE, loader.load(image.url).dataSource)
                val raw = loader.original(picture)
                val digest = MessageDigest.getInstance("SHA-256").digest(raw).toHexString()
                assertEquals(expected[i], digest, "Source image changed at index $i")
                val file = Files.write(dir.resolve("article-$i.jpg"), raw)
                val bitmap = picture.image.toBitmap().asComposeImageBitmap()
                assertEquals(800, bitmap.width)
                assertEquals(450, bitmap.height)
                val pixels = IntArray(bitmap.width * bitmap.height)
                bitmap.readPixels(pixels)
                val reference = ImageIO.read(file.toFile())
                assertContentEquals(reference.getRGB(0, 0, 800, 450, null, 0, 800), pixels)
                val native = BufferedImage(bitmap.width, bitmap.height, BufferedImage.TYPE_INT_ARGB)
                native.setRGB(0, 0, bitmap.width, bitmap.height, pixels, 0, bitmap.width)
                ImageIO.write(native, "png", dir.resolve("native-$i.png").toFile())
                val frame = ArticleImage.render(file, 400)
                assertEquals(225, frame.height)
                ImageIO.write(frame, "png", dir.resolve("rendered-$i.png").toFile())
                println("image=$i size=${bitmap.width}x${bitmap.height} sha256=$digest")
            }
        }
        ArticleImageLoader(PlatformContext.INSTANCE, cacheDirectory = cache).use { loader ->
            for (image in images) {
                val result = loader.offline(image.url, 1280)
                assertEquals(DataSource.DISK, result.dataSource)
            }
        }
        println("rendered=${images.size} cache=NETWORK/MEMORY_CACHE/DISK dir=$dir")
    }

    private suspend fun ArticleImageLoader.offline(url: String, size: Int): SuccessResult {
        val request = request(url, size).newBuilder().networkCachePolicy(CachePolicy.DISABLED).build()
        return coil.execute(request) as SuccessResult
    }

    @Test
    fun renderTallNewsTiles() = runBlocking {
        val post = SiteDirectory(FileOriginCache(root.resolve("last-origin"))).use { it.article("46368").post }
        require("警方通报" in post.title)
        val address = post.blocks.filterIsInstance<ContentBlock.Image>()[1].url
        val dir = Files.createTempDirectory(root, "tiles-")
        val cache = dir.resolve("cache").toString().toPath()
        val previewSize = 384
        ArticleImageLoader(PlatformContext.INSTANCE, cacheDirectory = cache).use { loader ->
            val first = loader.load(address, previewSize)
            assertEquals(DataSource.NETWORK, first.dataSource)
            assertTrue(first.image.height in 1..previewSize)
            assertEquals(DataSource.MEMORY_CACHE, loader.load(address, previewSize).dataSource)
        }
        ArticleImageLoader(PlatformContext.INSTANCE, cacheDirectory = cache).use { loader ->
            val preview = loader.offline(address, previewSize)
            assertEquals(DataSource.DISK, preview.dataSource)
            // ImageIO is an independent test oracle only. ZoomImage gets its own source from Coil.
            val reference = ImageIO.read(loader.original(preview).inputStream())
            val w = reference.width
            val h = reference.height
            assertTrue(h >= 2 * w && h > previewSize)
            val source = loader.subsamplingSource(preview)
            createTileDecoder(
                Logger("LiveTiles"), source,
                IntSizeCompat(preview.image.width, preview.image.height), emptyList(),
            ).getOrThrow().use { decoder ->
                assertEquals(w, decoder.imageInfo.width)
                assertEquals(h, decoder.imageInfo.height)
                var count = 0
                var different = 0
                for (top in 0 until h step 256) {
                    for (left in 0 until w step 256) {
                        val rect = IntRectCompat(left, top, minOf(left + 256, w), minOf(top + 256, h))
                        checkNotNull(decoder.decode(rect, 1)).use { tile ->
                            val pixels = IntArray(rect.width * rect.height)
                            tile.asComposeBitmap().readPixels(pixels)
                            val expected = reference.getRGB(left, top, rect.width, rect.height, null, 0, rect.width)
                            different += pixels.indices.count { pixels[it] != expected[it] }
                            count++
                        }
                    }
                }
                val middle = IntRectCompat(0, h / 2, 256, h / 2 + 256)
                checkNotNull(decoder.decode(middle, 2)).use {
                    assertEquals(128, it.width)
                    assertEquals(128, it.height)
                }
                val report = "post=46368 size=${w}x$h preview=${preview.image.width}x${preview.image.height} " +
                    "tiles=$count pixels=${w * h} different=$different sampled=128x128"
                Files.writeString(dir.resolve("tiles.txt"), report)
                println("$report dir=$dir")
                assertEquals(0, different)
            }
            verifyZoomFrames(loader, address, previewSize)
        }
    }

    // Feed only the supported, approved resources to the independent decoder via stdin.
    // Neither temporary URLs nor FFmpeg's online diagnostics belong in files or command arguments.
    private fun streamIndex(uri: URI, vod: HlsPlaylist.Vod): String = buildString {
        fun resolve(path: String) = uri.resolve(path).also { require(it.origin() in allowed) }.toASCIIString()
        appendLine("#EXTM3U")
        appendLine("#EXT-X-VERSION:3")
        appendLine("#EXT-X-TARGETDURATION:" + kotlin.math.ceil(vod.segments.maxOf { it.duration }).toInt())
        appendLine("#EXT-X-MEDIA-SEQUENCE:" + vod.segments.first().sequence)
        var last: HlsPlaylist.Aes128? = null
        for (part in vod.segments) {
            if (part.discontinuity) appendLine("#EXT-X-DISCONTINUITY")
            val key = part.key
            if (key !== last) {
                if (key == null) appendLine("#EXT-X-KEY:METHOD=NONE")
                else {
                    append("#EXT-X-KEY:METHOD=AES-128,URI=\"" + resolve(key.uri) + "\"")
                    key.iv?.let { append(",IV=0x$it") }
                    appendLine()
                }
                last = key
            }
            appendLine("#EXTINF:" + part.duration + ",")
            appendLine(resolve(part.uri))
        }
        appendLine("#EXT-X-ENDLIST")
    }

    @Test
    fun downloadNewsVideo() = runBlocking {
        val source = load().post.blocks.filterIsInstance<ContentBlock.Video>().single().sources.first { it.quality == "h264" }
        val dir = Files.createTempDirectory(root, "video-")
        val store = MediaStore(allowed.map(::URI).toSet())
        val index = store.video(source, dir.resolve("offline"))
        val text = Files.readString(index)
        assertTrue(!text.contains("http") && !text.contains("KEY:"))
        fun runTool(vararg args: String, manifest: String? = null) {
            val log = dir.resolve("playback.log")
            val output = if (manifest == null) ProcessBuilder.Redirect.appendTo(log.toFile())
                else ProcessBuilder.Redirect.DISCARD
            val builder = ProcessBuilder(*args).directory(dir.toFile())
                .redirectErrorStream(true).redirectOutput(output)
            builder.environment()["SDL_VIDEODRIVER"] = "dummy"
            builder.environment()["SDL_AUDIODRIVER"] = "dummy"
            val process = builder.start()
            try {
                if (manifest != null) process.outputStream.use { it.write(manifest.toByteArray()) }
                check(process.waitFor(180, TimeUnit.SECONDS)) { "Media tool timed out" }
                assertEquals(0, process.exitValue(), if (manifest == null) "See $log" else "Online stream failed")
                if (manifest == null) assertTrue(Files.readString(log).isBlank(), "See $log")
            } finally {
                if (process.isAlive) process.destroyForcibly()
            }
        }
        runTool("ffmpeg", "-nostdin", "-v", "error", "-xerror", "-i", index.toString(),
            "-map", "0:v:0", "-map", "0:a:0", "-c", "copy", "-movflags", "+faststart", "rocket.mp4")
        for ((input, name) in listOf(index.toString() to "hls", "rocket.mp4" to "mp4")) {
            runTool("ffmpeg", "-nostdin", "-v", "error", "-xerror", "-i", input,
                "-map", "0:v:0", "-threads", "2", "-f", "hash", "-hash", "sha256", "$name.sha256")
        }
        val uri = URI(source.url)
        val manifest = streamIndex(uri, store.playlist(uri) as HlsPlaylist.Vod)
        runTool("ffmpeg", "-v", "error", "-xerror", "-protocol_whitelist", "pipe,crypto,tls,tcp,https",
            "-f", "hls", "-i", "pipe:0", "-map", "0:v:0", "-threads", "2",
            "-f", "hash", "-hash", "sha256", "online.sha256", manifest = manifest)
        val online = Files.readString(dir.resolve("online.sha256")).trim()
        assertTrue(Regex("SHA256=[0-9a-f]{64}").matches(online))
        for (file in listOf("hls.sha256", "mp4.sha256")) {
            assertEquals(online, Files.readString(dir.resolve(file)).trim())
        }
        runTool("ffplay", "-v", "error", "-threads", "2", "-autoexit", index.toString())
        println("index=" + index + " segments=" + text.lines().count { it.endsWith(".ts") })
    }
}
