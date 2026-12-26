package com.app.mrds.core.media

import coil3.PlatformContext
import coil3.request.ErrorResult
import coil3.request.SuccessResult
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toPath
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ArticleImageRedirectTest {
    private class RunningServer(val server: HttpServer, val pool: java.util.concurrent.ExecutorService) {
        val base: String get() = "http://127.0.0.1:${server.address.port}"
        fun close() {
            server.stop(0)
            pool.shutdownNow()
        }
    }

    private val running = mutableListOf<RunningServer>()

    private fun startServer(handler: (path: String) -> Triple<Int, Map<String, String>, ByteArray>): RunningServer {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val pool = Executors.newFixedThreadPool(4)
        server.executor = pool
        server.createContext("/") { exchange ->
            exchange.use {
                val (code, headers, body) = handler(it.requestURI.path)
                headers.forEach { (k, v) -> it.responseHeaders.add(k, v) }
                it.sendResponseHeaders(code, if (body.isEmpty()) -1L else body.size.toLong())
                if (body.isNotEmpty()) it.responseBody.write(body)
            }
        }
        server.start()
        return RunningServer(server, pool).also { running += it }
    }

    @AfterTest
    fun tearDown() {
        running.forEach { it.close() }
        running.clear()
    }

    private fun jpeg(): ByteArray {
        val img = BufferedImage(48, 32, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.color = Color(30, 160, 90)
        g.fillRect(0, 0, 48, 32)
        g.dispose()
        return ByteArrayOutputStream().also { ImageIO.write(img, "jpg", it) }.toByteArray()
    }

    @Test
    fun sameOriginRelativeRedirectLoadsImage() = runBlocking {
        val bytes = jpeg()
        val targetHits = AtomicInteger(0)
        val s2 = startServer { path ->
            when (path) {
                "/start.jpg" -> Triple(307, mapOf("Location" to "final.jpg"), ByteArray(0))
                "/final.jpg" -> {
                    targetHits.incrementAndGet()
                    Triple(200, emptyMap(), bytes)
                }
                "/sub/start.jpg" -> Triple(302, mapOf("Location" to "../final.jpg"), ByteArray(0))
                else -> Triple(404, emptyMap(), ByteArray(0))
            }
        }
        val loader = ArticleImageLoader(
            PlatformContext.INSTANCE,
            origins = setOf(s2.base),
            cacheDirectory = Files.createTempDirectory("img-redir-cache").toString().toPath(),
        )
        try {
            val result = loader.load("${s2.base}/start.jpg", 480)
            assertEquals(48, result.image.width)
            assertEquals(1, targetHits.get())
            val relativeResult = loader.load("${s2.base}/sub/start.jpg", 480)
            assertEquals(48, relativeResult.image.width)
            assertEquals(2, targetHits.get())
        } finally {
            loader.close()
        }
    }

    @Test
    fun redirectToUnapprovedOriginIsBlockedAndTargetNeverContacted() = runBlocking {
        val bytes = jpeg()
        val targetHits = AtomicInteger(0)
        val target = startServer { _ ->
            targetHits.incrementAndGet()
            Triple(200, emptyMap(), bytes)
        }
        val source = startServer { _ ->
            Triple(302, mapOf("Location" to "${target.base}/stolen.jpg"), ByteArray(0))
        }
        val loader = ArticleImageLoader(
            PlatformContext.INSTANCE,
            origins = setOf(source.base),
            cacheDirectory = Files.createTempDirectory("img-redir-block-cache").toString().toPath(),
        )
        try {
            val req = loader.request("${source.base}/start.jpg", 480)
            val res = loader.coil.execute(req)
            assertTrue(res is ErrorResult, "Expected ErrorResult for cross-origin redirect outside allowlist")
            assertTrue(res.throwable is ImageFetchFailure, "Redirect rejection should be an ImageFetchFailure, got ${res.throwable}")
            assertEquals(0, targetHits.get(), "Redirect to unapproved origin must never be requested")
        } finally {
            loader.close()
        }
    }

    @Test
    fun redirectWithoutLocationOrLoopFailsBounded() = runBlocking {
        val loopHits = AtomicInteger(0)
        val s = startServer { path ->
            when (path) {
                "/no-location.jpg" -> Triple(302, emptyMap(), ByteArray(0))
                else -> {
                    loopHits.incrementAndGet()
                    val next = if (path == "/a.jpg") "/b.jpg" else "/a.jpg"
                    Triple(302, mapOf("Location" to next), ByteArray(0))
                }
            }
        }
        val loader = ArticleImageLoader(
            PlatformContext.INSTANCE,
            origins = setOf(s.base),
            cacheDirectory = Files.createTempDirectory("img-redir-loop-cache").toString().toPath(),
        )
        try {
            assertFailsWith<ImageHttpException> { loader.load("${s.base}/no-location.jpg", 480) }
            assertFailsWith<ImagePayloadException> { loader.load("${s.base}/a.jpg", 480) }
            assertTrue(loopHits.get() in 1..30, "Redirect loop requests must be bounded: ${loopHits.get()}")
        } finally {
            loader.close()
        }
    }
}
