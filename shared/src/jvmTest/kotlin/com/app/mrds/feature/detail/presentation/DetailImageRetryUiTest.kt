package com.app.mrds.feature.detail.presentation

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import coil3.PlatformContext
import com.app.mrds.core.SemanticsQuery
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.PostBlock
import com.app.mrds.core.ui.theme.AppTheme
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.jetbrains.skia.EncodedImageFormat
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertTrue

class DetailImageRetryUiTest {
    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun inlineImageShowsRetryOnCdnEmptyFailureAndRecoversOnTap() = runBlocking {
        val b = BufferedImage(400, 300, BufferedImage.TYPE_INT_RGB)
        val g = b.createGraphics()
        g.color = Color(210, 40, 30)
        g.fillRect(0, 0, 400, 300)
        g.dispose()
        val jpeg = ByteArrayOutputStream().also { ImageIO.write(b, "jpg", it) }.toByteArray()

        val healthy = AtomicBoolean(false)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val pool = Executors.newFixedThreadPool(3)
        server.executor = pool
        server.createContext("/") { ex ->
            ex.use {
                val bytes = if (healthy.get()) jpeg else ByteArray(0)
                ex.responseHeaders.add("Content-Type", if (bytes.isEmpty()) "text/html" else "image/jpeg")
                ex.sendResponseHeaders(200, bytes.size.toLong())
                if (bytes.isNotEmpty()) ex.responseBody.write(bytes)
            }
        }
        server.start()
        val url = "http://127.0.0.1:${server.address.port}/cdn-empty.jpg"
        val loader = ArticleImageLoader(PlatformContext.INSTANCE, origins = setOf("http://127.0.0.1:${server.address.port}"))
        try {
            withContext(Dispatchers.Main) {
                val scene = ImageComposeScene(420, 420, coroutineContext = Dispatchers.Main) {
                    AppTheme(dynamicColor = false) {
                        DetailBlockContent(
                            block = PostBlock.Image("b0", "m0", url, "故障图"),
                            bodyTextSizeSp = 16, isCompact = false, isFocus = false, isHeroImage = false,
                            imageLoader = loader, localImagePath = null, onOpenImage = {}, videoContent = {},
                        )
                    }
                }
                try {
                    var nanos = 0L
                    var retryNodeFound = false
                    for (i in 0 until 50) {
                        nanos += 100_000_000L
                        scene.render(nanos).close()
                        val root = scene.semanticsOwners.first().rootSemanticsNode
                        if (SemanticsQuery.findByText(root, "图片加载失败，点此重试") != null) {
                            retryNodeFound = true
                            break
                        }
                        delay(100)
                    }
                    assertTrue(retryNodeFound, "Failure placeholder with retry prompt did not appear")
                    // Confirm it does NOT open gallery while failed; tapping triggers reload.
                    healthy.set(true)
                    val rootBefore = scene.semanticsOwners.first().rootSemanticsNode
                    val retryText = SemanticsQuery.findByText(rootBefore, "图片加载失败，点此重试")!!
                    assertTrue(SemanticsQuery.click(retryText), "Retry click not handled")

                    var recoveredRedPixels = 0
                    for (i in 0 until 50) {
                        nanos += 100_000_000L
                        val frame = scene.render(nanos)
                        val bytes = frame.encodeToData(EncodedImageFormat.PNG)!!.bytes
                        frame.close()
                        val buffered = ImageIO.read(ByteArrayInputStream(bytes))
                        recoveredRedPixels = 0
                        for (y in 0 until buffered.height step 2) {
                            for (x in 0 until buffered.width step 2) {
                                val rgb = buffered.getRGB(x, y)
                                if ((rgb ushr 16 and 0xff) > 180 && (rgb ushr 8 and 0xff) < 80) recoveredRedPixels++
                            }
                        }
                        if (recoveredRedPixels > 10_000) break
                        delay(100)
                    }
                    assertTrue(recoveredRedPixels > 10_000, "Image did not recover after tapping retry (red=$recoveredRedPixels)")
                } finally {
                    scene.close()
                }
            }
        } finally {
            loader.close()
            server.stop(0)
            pool.shutdownNow()
        }
    }
}
