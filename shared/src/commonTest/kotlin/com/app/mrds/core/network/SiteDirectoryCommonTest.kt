package com.app.mrds.core.network

import com.app.mrds.core.error.toAppError
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private class FakeNetworkMonitor(initial: NetworkState) : NetworkMonitor {
    private val _state = MutableStateFlow(initial)
    override val state: StateFlow<NetworkState> = _state
    override fun start() = Unit
    override fun stop() = Unit
    override fun close() = Unit

    fun emit(connected: Boolean, kind: NetworkKind) {
        val prev = _state.value
        _state.value = NetworkState(connected, kind, prev.generation + 1L)
    }
}

class SiteDirectoryCommonTest {
    private val homeHtml = """
        <html><body>
          <nav><a href="/category/news/">新闻</a></nav>
          <article><div class="post-card"><a href="/archives/8316/">火箭发射</a></div></article>
        </body></html>
    """.trimIndent()

    private val articleHtml = """
        <html><body>
          <h1>火箭发射测试</h1>
          <article><div class="post-content" itemprop="articleBody">
            <p>正文测试段落</p>
            <img src="/zw.png" data-src="https://pic.tukqxb.cn/a.jpg">
          </div></article>
        </body></html>
    """.trimIndent()

    @Test
    fun cachedHomeServesTheFirstRequestWithoutDiscoveryOrDuplicateGet() = runBlocking {
        val engine = MockEngine { req ->
            if (req.url.toString() == "https://cached.example/") respond(homeHtml)
            else respond("", HttpStatusCode.NotFound)
        }
        createPublicHttpClient(engine).use { client ->
            SiteDirectory(
                cache = InMemoryOriginCache("https://cached.example"),
                hostValidator = HostValidator { it.endsWith(".example") },
                httpClient = client,
                seedOrigin = "https://seed.example",
                fallbackPortals = emptyList(),
            ).use { site ->
                assertEquals(homeHtml, site.get("/") { html, _ -> html })
                assertEquals(listOf("https://cached.example/"), engine.requestHistory.map { it.url.toString() })
            }
        }
    }

    @Test
    fun slowMirrorAndSlowArticleDoNotBlockOtherPages() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        val engine = MockEngine { req ->
            if (req.url.host == "slow.example") delay(5_000)
            if (req.url.encodedPath == "/article") {
                started.complete(Unit)
                gate.await()
            }
            respond(homeHtml)
        }
        createPublicHttpClient(engine).use { client ->
            PublicPages(hostValidator = HostValidator { true }, origins = listOf("https://slow.example", "https://fast.example"), httpClient = client).use { pages ->
                withTimeout(2_000) {
                    val article = async { pages.get("/article", { true }) { html, _ -> html } }
                    started.await()
                    assertEquals(homeHtml, pages.get("/comments", { true }) { html, _ -> html })
                    gate.complete(Unit)
                    article.await()
                }
            }
        }
        Unit
    }

    @Test
    fun anonymousClientAndErrorsNeverExposeSecrets() = runBlocking {
        val engine = MockEngine { respond("ok") }
        val sensitive = listOf(HttpHeaders.Authorization, HttpHeaders.ProxyAuthorization, HttpHeaders.Cookie)
        createPublicHttpClient(engine).use { client ->
            client.get("https://safe.example/") { sensitive.forEach { header(it, "secret") } }
        }
        assertTrue(sensitive.all { engine.requestHistory.single().headers[it] == null })
        assertTrue("secret" !in IllegalStateException("https://a.example/?sig=secret").toAppError().toString())
    }

    @Test
    fun rejectedDnsAnswersAreNeverContacted() = runBlocking {
        val engine = MockEngine { respond(homeHtml) }
        createPublicHttpClient(engine).use { client ->
            SiteDirectory(
                cache = InMemoryOriginCache("https://private.example"),
                hostValidator = HostValidator { it == "safe.example" },
                httpClient = client,
                seedOrigin = "https://safe.example",
                fallbackPortals = emptyList(),
            ).use { site ->
                assertEquals(homeHtml, site.get("/") { html, _ -> html })
                assertTrue(engine.requestHistory.all { it.url.host == "safe.example" })
            }
        }
    }

    @Test
    fun discoversDirectoryFollowsRedirectSelectsHealthyOriginAndPersistsCache() = runBlocking {
        val requests = MutableStateFlow(emptyList<String>())
        val engine = MockEngine { req ->
            val url = req.url.toString()
            requests.update { it + url }
            when (url) {
                "https://seed.example/ybml.html" -> respond(
                    content = """
                        <div class="post-content">
                          <p>每日大赛最新网址: https://portal.example</p>
                          <p>每日大赛永久地址: https://mrds.com</p>
                        </div>
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                )
                "https://portal.example" -> respond(
                    content = "",
                    status = HttpStatusCode.Found,
                    headers = headersOf(HttpHeaders.Location, "https://lines.example"),
                )
                "https://lines.example" -> respond(
                    content = """
                        <a data-line="1" data-group="primary" data-base="https://m1.example" href="https://m1.example"></a>
                        <a data-line="2" data-group="backup" data-base="https://m2.example" href="https://m2.example"></a>
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                )
                "https://m1.example/" -> respond("<html>down</html>", HttpStatusCode.ServiceUnavailable)
                "https://m2.example/" -> respond(homeHtml, HttpStatusCode.OK)
                "https://m2.example/archives/8316/" -> respond(articleHtml, HttpStatusCode.OK)
                else -> respond("missing", HttpStatusCode.NotFound)
            }
        }
        val cache = InMemoryOriginCache()
        val client = createPublicHttpClient(engine)
        SiteDirectory(
            cache = cache,
            hostValidator = HostValidator { it.endsWith(".example") },
            httpClient = client,
            seedOrigin = "https://seed.example",
            permanentOrigin = "https://mrds.com",
        ).use { site ->
            val article = site.article("8316")
            assertEquals("8316", article.post.id)
            assertEquals("m2.example", article.host)
            assertEquals("https://m2.example", cache.read())
            assertTrue(site.lines.any { it.origin == "https://m2.example" })
            assertTrue("https://m1.example/archives/8316/" !in requests.value)
        }
    }

    @Test
    fun staleCachedOriginAndRedirectLoopFallBackToPortalAndReactToNetworkSwitch() = runBlocking {
        var mirror1Healthy = false
        val requests = MutableStateFlow(emptyList<String>())
        val engine = MockEngine { req ->
            val url = req.url.toString()
            requests.update { it + url }
            when (url) {
                "https://dead-cached.example/ybml.html",
                "https://seed.example/ybml.html",
                "https://mrds.com/ybml.html" -> respond("unavailable", HttpStatusCode.ServiceUnavailable)
                "https://loop-a.example" -> respond("""<a href="https://loop-b.example/" target="_self">加载中...</a>""", HttpStatusCode.OK)
                "https://loop-b.example" -> respond("""<a href="https://loop-a.example/" target="_self">加载中...</a>""", HttpStatusCode.OK)
                "https://portal-ok.example" -> respond(
                    content = """
                        <a data-line="1" data-group="primary" data-base="https://m1.example" href="https://m1.example"></a>
                        <a data-line="2" data-group="backup" data-base="https://m2.example" href="https://m2.example"></a>
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                )
                "https://m1.example/" -> if (mirror1Healthy) respond(homeHtml, HttpStatusCode.OK) else respond("err", HttpStatusCode.BadGateway)
                "https://m2.example/" -> {
                    delay(50)
                    respond(homeHtml, HttpStatusCode.OK)
                }
                "https://m1.example/archives/8316/",
                "https://m2.example/archives/8316/" -> respond(articleHtml, HttpStatusCode.OK)
                else -> respond("missing", HttpStatusCode.NotFound)
            }
        }
        val monitor = FakeNetworkMonitor(NetworkState(true, NetworkKind.WIFI, 1L))
        val cache = InMemoryOriginCache("https://dead-cached.example")
        val client = createPublicHttpClient(engine)
        SiteDirectory(
            cache = cache,
            refreshAfterMs = 60_000L,
            hostValidator = HostValidator { it.endsWith(".example") },
            networkMonitor = monitor,
            httpClient = client,
            seedOrigin = "https://seed.example",
            permanentOrigin = "https://mrds.com",
            fallbackPortals = listOf("https://loop-a.example", "https://portal-ok.example"),
        ).use { site ->
            val first = site.article("8316")
            assertEquals("m2.example", first.host)
            assertEquals("https://m2.example", cache.read())
            // Loop guard visits loop-a -> loop-b -> stops when loop-a is already in visited set.
            assertEquals(1, requests.value.count { it == "https://loop-a.example" })
            assertEquals(1, requests.value.count { it == "https://loop-b.example" })

            // Simulate network recovery / transport switch: m1 becomes healthy and should be re-probed.
            mirror1Healthy = true
            monitor.emit(false, NetworkKind.OFFLINE)
            monitor.emit(true, NetworkKind.CELLULAR)
            val second = site.article("8316")
            assertEquals("8316", second.post.id)
            assertEquals("m1.example", second.host)
            assertTrue(requests.value.count { it == "https://m1.example/" } >= 2)
        }
    }

    @Test
    fun clientErrorDoesNotReplayToSecondOrigin() = runBlocking {
        val requests = MutableStateFlow(emptyList<String>())
        val engine = MockEngine { req ->
            val url = req.url.toString()
            requests.update { it + url }
            when {
                req.url.encodedPath == "/" -> respond(homeHtml, HttpStatusCode.OK)
                req.url.encodedPath == "/archives/404/" -> respond("not found", HttpStatusCode.NotFound)
                else -> respond("ok", HttpStatusCode.OK)
            }
        }
        PublicPages(
            hostValidator = HostValidator { true },
            origins = listOf("https://m1.example", "https://m2.example"),
            httpClient = createPublicHttpClient(engine),
        ).use { pages ->
            assertFailsWith<NonRetryableHttpException> {
                pages.get("/archives/404/", { true }) { html, _ -> html }
            }
            assertEquals(1, requests.value.count { it.endsWith("/archives/404/") })
        }
    }

    @Test
    fun fakeIpAddressValidatorMatchesOnlyOffLinkRfc2544Hosts() {
        fun ipv4(a: Int, b: Int, c: Int, d: Int) = byteArrayOf(a.toByte(), b.toByte(), c.toByte(), d.toByte())
        fun v4Mapped(a: Int, b: Int, c: Int, d: Int) = byteArrayOf(
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0xff.toByte(), 0xff.toByte(),
            a.toByte(), b.toByte(), c.toByte(), d.toByte(),
        )

        assertTrue(isFakeIpAddress(ipv4(198, 18, 0, 2)))
        assertTrue(isFakeIpAddress(ipv4(198, 19, 255, 254)))
        assertTrue(isFakeIpAddress(v4Mapped(198, 18, 1, 5)))
        assertFalse(isFakeIpAddress(ipv4(198, 18, 0, 0)))
        assertFalse(isFakeIpAddress(ipv4(198, 18, 0, 1)))
        assertFalse(isFakeIpAddress(ipv4(192, 168, 1, 1)))
        assertFalse(isFakeIpAddress(ipv4(10, 0, 0, 1)))
        assertFalse(isFakeIpAddress(ipv4(127, 0, 0, 1)))
        assertFalse(isFakeIpAddress(ipv4(1, 1, 1, 1)))
    }

    @Test
    fun proxyLatencyCachedOriginCompletesSingleRequestWithoutStormingDiscovery() = runBlocking {
        val engine = MockEngine { req ->
            if (req.url.toString() == "https://cached.example/") {
                delay(950)
                respond(homeHtml)
            } else {
                respond("", HttpStatusCode.NotFound)
            }
        }
        createPublicHttpClient(engine).use { client ->
            SiteDirectory(
                cache = InMemoryOriginCache("https://cached.example"),
                hostValidator = HostValidator { it.endsWith(".example") },
                httpClient = client,
                seedOrigin = "https://seed.example",
                permanentOrigin = "https://mrds.com",
                fallbackPortals = listOf("https://fallback.example"),
            ).use { site ->
                assertEquals(homeHtml, site.get("/") { html, _ -> html })
                assertEquals(listOf("https://cached.example/"), engine.requestHistory.map { it.url.toString() })
            }
        }
    }

    @Test
    fun fastFailingCachedOriginWakesFallbackImmediately() = runBlocking {
        val engine = MockEngine { req ->
            when (req.url.toString()) {
                "https://cached.example/" -> respond("down", HttpStatusCode.ServiceUnavailable)
                "https://seed.example/" -> respond(homeHtml)
                else -> respond("", HttpStatusCode.NotFound)
            }
        }
        createPublicHttpClient(engine).use { client ->
            SiteDirectory(
                cache = InMemoryOriginCache("https://cached.example"),
                hostValidator = HostValidator { it.endsWith(".example") },
                httpClient = client,
                seedOrigin = "https://seed.example",
                permanentOrigin = "https://mrds.com",
                fallbackPortals = emptyList(),
            ).use { site ->
                withTimeout(1_000) {
                    assertEquals(homeHtml, site.get("/") { html, _ -> html })
                }
                assertTrue(engine.requestHistory.any { it.url.toString() == "https://seed.example/" })
            }
        }
    }
}
