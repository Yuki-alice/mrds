package com.app.mrds.core.network

import com.app.mrds.core.parser.DetailParser
import com.app.mrds.core.parser.ListParser
import com.app.mrds.core.parser.PageParsers
import com.app.mrds.core.parser.PostDetail
import io.ktor.client.HttpClient
import io.ktor.client.plugins.RedirectResponseException
import io.ktor.client.plugins.timeout
import io.ktor.client.request.prepareGet
import io.ktor.http.HttpHeaders
import io.ktor.http.Url
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.TimeSource

/** Anonymous, site-specific discovery. Cached hosts are hints, never destinations for credentials. */
internal class SiteDirectory(
    private val cache: OriginCache = InMemoryOriginCache(),
    private val refreshAfterMs: Long = DEFAULT_REFRESH_MS,
    private val hostValidator: HostValidator = platformHostValidator(),
    private val networkMonitor: NetworkMonitor? = null,
    httpClient: HttpClient? = null,
    private val seedOrigin: String = DEFAULT_SEED,
    private val permanentOrigin: String = DEFAULT_PERMANENT,
    private val fallbackPortals: List<String> = DEFAULT_FALLBACK_PORTALS,
) : AutoCloseable {
    private val ownsClient = httpClient == null
    private val client = httpClient ?: createPublicHttpClient(timeoutMs = 10_000L)
    private val clock = TimeSource.Monotonic.markNow()
    private fun now() = clock.elapsedNow().inWholeMilliseconds
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val meter = NetworkMeter()
    private val discovery = Mutex()
    private val probeSlots = Semaphore(3)
    private val persistence = Mutex()
    private var lastGood: String? = null
    private val current = MutableStateFlow<Routes?>(null)

    private class Routes(
        val pages: PublicPages,
        val lines: List<PageParsers.Line>,
        val deadline: Long,
    )

    private class Ready(val routes: Routes, val home: PublicPages.Home? = null)

    val lines: List<PageParsers.Line> get() = current.value?.lines.orEmpty()
    private fun generation() = networkMonitor?.state?.value?.generation ?: 0L

    private suspend fun publicRoot(value: String): String? =
        httpsRoot(value)?.takeIf { hostValidator.isPublicHost(Url(it).host) }

    private suspend fun request(url: String): Pair<String?, String> {
        return try {
            meter.request()
            client.prepareGet(url) { timeout { requestTimeoutMillis = 5_000L } }.execute { response ->
                null to response.readLimitedUtf8(MAX_DIRECTORY_BYTES)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: RedirectResponseException) {
            val location = e.response.headers[HttpHeaders.Location]
                ?: throw IllegalStateException("Missing redirect location")
            location to ""
        }
    }

    private suspend fun resolveLines(start: String): List<PageParsers.Line> {
        var current = start
        val seen = mutableSetOf<String>()
        repeat(4) {
            if (!seen.add(current)) return emptyList()
            val (redirect, html) = request(current)
            val links = PageParsers.directoryLines(html, current)
            if (links.isNotEmpty()) return links.take(8)
            val next = redirect ?: PageParsers.loadingTarget(html, current) ?: return emptyList()
            val resolvedNext = if (next.startsWith("/")) current + next else next
            current = publicRoot(resolvedNext) ?: return emptyList()
        }
        return emptyList()
    }

    private suspend fun discover(sources: List<String>, excluded: Set<String>, all: Boolean): Ready? {
        val visited = MutableStateFlow(emptySet<String>())
        suspend fun portal(value: String): Ready? {
            val root = httpsRoot(value) ?: return null
            if (root == permanentOrigin) return null
            while (true) {
                val seen = visited.value
                if (root in seen) return null
                if (visited.compareAndSet(seen, seen + root)) break
            }
            val lines = resolveLines(publicRoot(root) ?: return null)
                .filter { httpsRoot(it.origin)?.let { origin -> origin !in excluded } == true }
            return prepare(lines.map { it.origin }, lines, all)
        }
        val published = sources.mapIndexed { index, source ->
            suspend {
                delay(index * 600L)
                val page = requireNotNull(publicRoot(source)) + "/ybml.html"
                val origins = PageParsers.publishedOrigins(request(page).second, page)
                if (permanentOrigin !in origins) null else scope.firstSuccess(
                    origins.take(3).mapIndexed { portalIndex, entry ->
                        suspend {
                            delay(portalIndex * 250L)
                            portal(entry)
                        }
                    },
                )
            }
        }
        return scope.firstSuccess(published + fallbackPortals.take(2).mapIndexed { index, entry ->
            suspend {
                delay(500L + index * 350L)
                portal(entry)
            }
        })
    }

    private fun validHome(html: String): Boolean =
        "post-card" in html && PageParsers.parseCategories(html).isNotEmpty() &&
            ListParser.parse(html, permanentOrigin).items.isNotEmpty()

    private suspend fun prepare(
        origins: List<String>,
        lines: List<PageParsers.Line> = emptyList(),
        all: Boolean = false,
    ): Ready? {
        if (origins.isEmpty()) return null
        val pages = PublicPages(
            origins, networkKey = ::generation, httpClient = client,
            hostValidator = hostValidator, meter = meter, owner = scope, probeSlots = probeSlots,
        )
        val home = pages.probe(::validHome, all)
        return Ready(Routes(pages, lines, now() + refreshAfterMs), home)
    }

    private suspend fun cached(): String? = try {
        cache.read()?.let(::httpsRoot)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private suspend fun remember(origin: String, routes: Routes) = persistence.withLock {
        if (origin == lastGood || current.value !== routes) return@withLock
        try {
            cache.write(origin)
            lastGood = origin
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // A read-only cache should not prevent reading a verified page.
        }
    }

    /** Single discovery per cold start or retired pool. Warm reads never wait for refresh. */
    private suspend fun resolve(
        replacing: Routes?,
        excluded: Set<String> = emptySet(),
        manual: Boolean = false,
    ): Ready = discovery.withLock {
        val existing = current.value
        if (existing != null && existing !== replacing) return Ready(existing)
        val start = now()
        val startGeneration = generation()
        val previous = persistence.withLock { lastGood } ?: cached()
        val sources = listOfNotNull(previous, seedOrigin, permanentOrigin).distinct()
        val candidates = sources.filterNot { it in excluded }
        val cold = replacing == null && !manual
        val cachedCandidate = previous?.takeIf { cold && it !in excluded }
        val cachedFailed = if (cachedCandidate != null) CompletableDeferred<Unit>() else null
        val tasks = candidates.mapIndexed { index, candidate ->
            suspend {
                when {
                    candidate == cachedCandidate -> {
                        var resolved: Ready? = null
                        try {
                            resolved = prepare(listOf(candidate))
                            resolved
                        } finally {
                            if (resolved == null) cachedFailed?.complete(Unit)
                        }
                    }
                    cachedFailed != null -> {
                        withTimeoutOrNull(1_800L) { cachedFailed.await() }
                        if (candidate == permanentOrigin) delay(600L)
                        prepare(listOf(candidate))
                    }
                    else -> {
                        val headStart = if (!cold) 900L else if (index > 0) 350L else 0L
                        delay(headStart + if (candidate == permanentOrigin) 1_000L else 0L)
                        prepare(listOf(candidate))
                    }
                }
            }
        }
        val result = if (manual) {
            withTimeoutOrNull(12_000L) { discover(sources, excluded, true) }
                ?: prepare(candidates, all = true)
        } else {
            withTimeoutOrNull(12_000L) {
                scope.firstSuccess(tasks + listOf(suspend {
                    if (cachedFailed != null) {
                        withTimeoutOrNull(1_800L) { cachedFailed.await() }
                    } else if (cold) {
                        delay(350L)
                    }
                    discover(sources, excluded, false)
                }))
            }
        }
        if (startGeneration != generation()) throw NoHealthyOrigin()
        if (result == null) {
            meter.failure("无可用线路")
            if (existing != null) {
                current.compareAndSet(existing, Routes(existing.pages, existing.lines, now() + 60_000L))
            }
            throw NoHealthyOrigin()
        }
        current.value = result.routes
        meter.discovery(now() - start)
        result
    }

    suspend fun refresh() = withContext(Dispatchers.Default) {
        resolve(current.value, manual = true)
        Unit
    }

    suspend fun status(): List<RouteTracker.Status> = current.value?.pages?.status().orEmpty()

    suspend fun onNetworkChanged() {
        current.value?.pages?.networkChanged()
    }

    class Article(val url: String, val host: String, val post: PostDetail)

    suspend fun article(id: String): Article {
        require(id.matches(Regex("[0-9]+")))
        return get("/archives/$id/") { html, url ->
            val post = try {
                DetailParser.parse(html, url)
            } catch (e: IllegalArgumentException) {
                throw IllegalStateException("Mirror did not return an article", e)
            }
            if (post.id != id) throw IllegalStateException("Mirror returned a different article")
            Article(url = url, host = Url(url).host.lowercase(), post = post)
        }
    }

    suspend fun <T> get(path: String, parse: (String, String) -> T): T = withContext(Dispatchers.Default) {
        require(path.startsWith("/") && !path.startsWith("//") && path.none { it in "?#\\" || it.isISOControl() })
        val warm = current.value
        val network = generation()
        val ready = if (warm != null) Ready(warm) else try {
            resolve(null)
        } catch (e: NoHealthyOrigin) {
            if (network == generation()) throw e
            resolve(null)
        }
        if (warm != null && now() >= warm.deadline && !discovery.isLocked) {
            scope.launch {
                try {
                    resolve(warm)
                } catch (_: NoHealthyOrigin) {
                    // Keep serving the previous verified pool during a publication outage.
                }
            }
        }
        suspend fun read(source: Ready, attempts: Int): T {
            val (result, origin) = source.routes.pages.get(path, ::validHome, source.home, attempts) { html, url ->
                parse(html, url) to url.removeSuffix(path)
            }
            remember(origin, source.routes)
            return result
        }
        try {
            read(ready, 2)
        } catch (e: PageAttemptsFailed) {
            if (e.attempted.size >= 2) {
                current.compareAndSet(ready.routes, null)
                throw e
            }
            val next = try {
                resolve(ready.routes, e.attempted)
            } catch (_: NoHealthyOrigin) {
                throw e
            }
            meter.retry()
            read(next, 1)
        } catch (_: NoHealthyOrigin) {
            read(resolve(ready.routes), 2)
        }
    }

    override fun close() {
        scope.cancel()
        if (ownsClient) client.close()
    }

    companion object {
        const val DEFAULT_REFRESH_MS: Long = 15 * 60_000L
        const val DEFAULT_PERMANENT: String = "https://mrds.com"
        const val DEFAULT_SEED: String = "https://ajagnafdfbmwjpvabc.qqhixzqh.cc"
        val DEFAULT_FALLBACK_PORTALS: List<String> = listOf("https://mrdsb2.com", "https://meiridasai33.com")
        private const val MAX_DIRECTORY_BYTES = 1024 * 1024
    }
}
