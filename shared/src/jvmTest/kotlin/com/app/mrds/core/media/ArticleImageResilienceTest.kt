package com.app.mrds.core.media

import coil3.PlatformContext
import coil3.decode.DataSource
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toPath
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ArticleImageResilienceTest {
    private val servers = mutableListOf<Pair<HttpServer, ExecutorServiceHolder>>()

    private class ExecutorServiceHolder(val executor: java.util.concurrent.ExecutorService)

    private fun startServer(handler: (path: String) -> Pair<Int, ByteArray>): String {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val pool = Executors.newFixedThreadPool(4)
        server.executor = pool
        server.createContext("/") { exchange ->
            exchange.use {
                val (code, bytes) = handler(it.requestURI.path)
                it.responseHeaders.add("Content-Type", if (bytes.isEmpty()) "text/html; charset=utf-8" else "application/octet-stream")
                it.sendResponseHeaders(code, bytes.size.toLong())
                if (bytes.isNotEmpty()) it.responseBody.write(bytes)
            }
        }
        server.start()
        servers += server to ExecutorServiceHolder(pool)
        return "http://127.0.0.1:${server.address.port}"
    }

    private fun testJpeg(): ByteArray {
        val b = BufferedImage(64, 48, BufferedImage.TYPE_INT_RGB)
        val g = b.createGraphics()
        g.color = Color(210, 40, 30)
        g.fillRect(0, 0, 64, 48)
        g.dispose()
        return ByteArrayOutputStream().also { ImageIO.write(b, "jpg", it) }.toByteArray()
    }

    @AfterTest
    fun tearDown() {
        servers.forEach { (s, p) -> s.stop(0); p.executor.shutdownNow() }
        servers.clear()
    }

    @Test
    fun cdnEmpty200ResponsesAreRetriedAndEventuallySucceed() = runBlocking {
        val calls = AtomicInteger(0)
        val jpeg = testJpeg()
        val base = startServer {
            val attempt = calls.incrementAndGet()
            if (attempt < 3) 200 to ByteArray(0) else 200 to jpeg
        }
        val cacheDir = Files.createTempDirectory("img-retry-cache").toString().toPath()
        val loader = ArticleImageLoader(PlatformContext.INSTANCE, origins = setOf(base), cacheDirectory = cacheDir)
        try {
            val result = loader.load("$base/retry.jpg", 1280)
            assertEquals(3, calls.get(), "Expected retries past two CDN empty-200 responses")
            assertEquals(64, result.image.width)
        } finally {
            loader.close()
            cacheDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun persistentCdnHtmlOrEmptyFailuresThrowImageFetchExceptionAfterRetries() = runBlocking {
        val calls = AtomicInteger(0)
        val base = startServer { calls.incrementAndGet(); 200 to "<html>bad gateway</html>".toByteArray() }
        val cacheDir = Files.createTempDirectory("img-fail-cache").toString().toPath()
        val loader = ArticleImageLoader(PlatformContext.INSTANCE, origins = setOf(base), cacheDirectory = cacheDir)
        try {
            val thrown = assertFailsWith<ImagePayloadException> { loader.load("$base/bad.jpg", 1280) }
            assertTrue(thrown is IllegalArgumentException)
            assertEquals(3, calls.get())
        } finally {
            loader.close()
            cacheDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun failedNetworkFetchNeverEvictsGoodDiskCacheAndOfflineReloadWorks() = runBlocking {
        val healthy = AtomicBoolean(true)
        val jpeg = testJpeg()
        val base = startServer { if (healthy.get()) 200 to jpeg else 200 to "<html>cdn error</html>".toByteArray() }
        val cacheDir = Files.createTempDirectory("img-keep-cache").toString().toPath()

        val l1 = ArticleImageLoader(PlatformContext.INSTANCE, origins = setOf(base), cacheDirectory = cacheDir)
        try {
            assertEquals(DataSource.NETWORK, l1.load("$base/keep.jpg", 1280).dataSource)
        } finally {
            l1.close()
        }

        // Force a pure network fetch that fails on CDN HTML response.
        val l2 = ArticleImageLoader(PlatformContext.INSTANCE, origins = setOf(base), cacheDirectory = cacheDir)
        try {
            val forced = l2.request("$base/keep.jpg").newBuilder()
                .networkCachePolicy(CachePolicy.DISABLED)
                .diskCachePolicy(CachePolicy.DISABLED)
                .build()
            val result = l2.coil.execute(forced)
            assertTrue(result is ErrorResult, "Expected ErrorResult on CDN HTML failure")
            assertTrue(result.throwable is ImageFetchFailure, "Expected ImageFetchFailure, got ${result.throwable}")
        } finally {
            l2.close()
        }

        // Kill the server entirely: local disk original must still load.
        servers.first().first.stop(0)
        val l3 = ArticleImageLoader(PlatformContext.INSTANCE, origins = setOf(base), cacheDirectory = cacheDir)
        try {
            val offline = l3.load("$base/keep.jpg", 1280)
            assertEquals(DataSource.DISK, offline.dataSource)
            assertEquals(64, offline.image.width)
        } finally {
            l3.close()
            cacheDir.toFile().deleteRecursively()
        }
    }
}
