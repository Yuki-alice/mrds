package com.app.mrds.core

import coil3.PlatformContext
import com.app.mrds.core.media.ArticleImage
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.media.MediaStore
import com.app.mrds.core.network.PublicPages
import com.app.mrds.core.parser.ContentBlock
import com.app.mrds.core.parser.DetailParser
import javax.imageio.ImageIO
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toPath
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Real loopback transfers and software playback. No website URLs or downloaded fixtures are executed. */
class MediaPipelineTest {
    private val root = Files.createTempDirectory(
        Files.createDirectories(Path.of(System.getProperty("mrds.mediaDir"))), "run-",
    )
    private val log = root.resolve("decoder.log")

    private fun execute(vararg args: String) {
        val builder = ProcessBuilder(*args).directory(root.toFile())
            .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.appendTo(log.toFile()))
        builder.environment()["SDL_VIDEODRIVER"] = "dummy"
        builder.environment()["SDL_AUDIODRIVER"] = "dummy"
        val process = builder.start()
        if (!process.waitFor(30, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            error("Decoder timed out")
        }
        assertEquals(0, process.exitValue(), Files.readString(log))
    }

    private fun hash(source: String, output: String): String {
        execute("ffmpeg", "-v", "error", "-xerror", "-i", source, "-map", "0:v:0",
            "-threads", "1", "-f", "hash", "-hash", "sha256", output)
        return Files.readString(root.resolve(output)).trim()
    }

    private fun play(source: String) {
        execute("ffplay", "-v", "error", "-autoexit", "-an", "-threads", "1", source)
        assertTrue(Files.readString(log).isBlank(), Files.readString(log))
    }

    @Test
    fun articleToOfflinePlayback() {
        execute("ffmpeg", "-v", "error", "-f", "lavfi", "-i", "testsrc2=size=320x180:rate=12",
            "-t", "2", "-c:v", "libx264", "-threads", "1", "-g", "12", "-pix_fmt", "yuv420p", "test.mp4")
        execute("ffmpeg", "-v", "error", "-i", "test.mp4", "-c", "copy", "-hls_time", "1",
            "-hls_playlist_type", "vod", "test.m3u8")
        val mp4 = root.resolve("mp4")
        val hls = root.resolve("hls")
        val original = hash("test.mp4", "reference.sha256")
        LocalNode().use { node ->
            val source = BufferedImage(320, 1200, BufferedImage.TYPE_INT_RGB)
            val pen = source.createGraphics()
            pen.color = Color.BLUE
            pen.fillRect(0, 0, 320, 1200)
            pen.color = Color.ORANGE
            pen.fillRect(0, 960, 320, 240)
            pen.dispose()
            ImageIO.write(source, "png", root.resolve("long.png").toFile())
            for (name in listOf("long.png", "test.mp4", "test.m3u8", "test0.ts", "test1.ts")) {
                node.content["/$name"] = Files.readAllBytes(root.resolve(name))
            }
            node.content["/archives/42/"] = """
                <div class="post-content" itemprop="articleBody">
                    <p>First paragraph</p><img src="/zw.png" data-sample="/long.png">
                    <div data-event="ad_click"><img src="/advert.png"></div>
                    <video src="/test.mp4"></video><p>Second paragraph</p>
                    <div class="dplayer" data-video_id="42b"
                         data-config='{"video":{"url":"/test.m3u8"}}'></div>
                </div>
            """.trimIndent().toByteArray()
            val post = PublicPages(listOf(node.origin.toString()), allowTestLoopback = true).use { client ->
                runBlocking { client.get("/archives/42/", { "ready" in it }, parse = DetailParser::parse) }
            }
            val store = MediaStore(setOf(node.origin))
            val image = post.blocks.filterIsInstance<ContentBlock.Image>().single()
            val file = runBlocking {
                val cache = root.resolve("cache").toString().toPath()
                ArticleImageLoader(PlatformContext.INSTANCE, setOf(node.origin.toString()), cache).use { loader ->
                    assertFailsWith<IllegalArgumentException> { loader.load("https://unexpected.invalid/sample.png") }
                    store.image(loader.original(loader.load(image.url)), root.resolve("images"))
                }
            }
            assertFailsWith<IOException> { ArticleImage.render(root.resolve("test.mp4"), 160) }
            val canvas = ArticleImage.render(file, 160)
            assertEquals(600, canvas.height)
            assertEquals(source.getRGB(2, 2), canvas.getRGB(1, 1))
            assertEquals(Color.ORANGE.rgb, canvas.getRGB(1, 599))
            ImageIO.write(canvas, "png", root.resolve("rendered.png").toFile())
            assertFalse(node.requests.contains("/advert.png"))
            val videos = post.blocks.filterIsInstance<ContentBlock.Video>().map { it.sources.single() }
            assertEquals(listOf("mp4", "hls"), videos.map { it.type })
            for (sourceVideo in videos) {
                play(sourceVideo.url)
                assertEquals(original, hash(sourceVideo.url, sourceVideo.type + "-online.sha256"))
            }
            node.content["/failed.mp4"] = "<html>error</html>".toByteArray()
            assertFailsWith<IOException> {
                store.video(videos[0].copy(url = node.origin.resolve("/failed.mp4").toString()), mp4)
            }
            assertTrue(Files.notExists(mp4))
            store.video(videos[0], mp4)
            node.content.remove("/test1.ts")
            assertFailsWith<IOException> { store.video(videos[1], hls) }
            assertTrue(Files.notExists(hls))
            node.content["/test1.ts"] = Files.readAllBytes(root.resolve("test1.ts"))
            store.video(videos[1], hls)
        }
        // Both sources must still decode after the server is shut down.
        for ((name, path) in mapOf("mp4" to mp4.resolve("video.mp4"), "hls" to hls.resolve("index.m3u8"))) {
            play(path.toString())
            assertEquals(original, hash(path.toString(), "$name-offline.sha256"))
        }
    }
}
