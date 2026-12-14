package com.app.mrds.core.network

import com.app.mrds.core.parser.DetailParser
import com.app.mrds.core.parser.ListParser
import com.app.mrds.core.parser.PageParsers
import com.app.mrds.core.parser.PostDetail
import io.ktor.client.HttpClient
import io.ktor.client.plugins.RedirectResponseException
import io.ktor.client.request.prepareGet
import io.ktor.http.HttpHeaders
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    private val mutex = Mutex()
    private var deadline = 0L
    private var pool: PublicPages? = null
    private var lastGood: String? = null
    private var lastNetworkGen: Long? = networkMonitor?.state?.value?.generation

    var lines: List<PageParsers.Line> = emptyList()
        private set

    private suspend fun publicRoot(value: String): String? {
        val url = try {
            Url(value.trim())
        } catch (_: Exception) {
            return null
        }
        val path = url.encodedPath
        val host = url.host.lowercase()
        if (url.protocol != URLProtocol.HTTPS ||
            (url.specifiedPort != 0 && url.specifiedPort != 443) ||
            url.user != null || url.password != null ||
            url.encodedQuery.isNotEmpty() || url.fragment.isNotEmpty() ||
            path !in setOf("", "/") ||
            !host.matches(HOST_REGEX)
        ) return null
        if (!hostValidator.isPublicHost(host)) return null
        return "https://$host"
    }

    private suspend fun request(url: String): Pair<String?, String> {
        return try {
            client.prepareGet(url).execute { response ->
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

    private suspend fun discover(sources: List<String>): List<PageParsers.Line> {
        val visited = mutableSetOf<String>()
        suspend fun tryPortal(entry: String): List<PageParsers.Line> {
            if (entry == permanentOrigin || !visited.add(entry)) return emptyList()
            val portal = publicRoot(entry) ?: return emptyList()
            return try {
                resolveLines(portal)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
        }
        for (source in sources) {
            if (source == permanentOrigin) {
                // Last published portals also work when both the cached mirror and seed have expired.
                for (entry in fallbackPortals) {
                    tryPortal(entry).takeIf { it.isNotEmpty() }?.let { return it }
                }
            }
            val page = "$source/ybml.html"
            val origins = try {
                PageParsers.publishedOrigins(request(page).second, page)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                continue
            }
            if (permanentOrigin !in origins) continue
            for (entry in origins.take(4)) {
                val found = tryPortal(entry)
                if (found.isNotEmpty()) return found
            }
        }
        return emptyList()
    }

    private suspend fun cached(): String? = try {
        cache.read()?.takeIf { it.length < 300 }?.let { publicRoot(it) }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private suspend fun remember(origin: String) {
        if (origin == lastGood) return
        lastGood = origin
        try {
            cache.write(origin)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // A read-only cache should not prevent reading a verified page in this session.
        }
    }

    suspend fun refresh() = mutex.withLock {
        refreshLocked()
    }

    private suspend fun refreshLocked() {
        val previous = lastGood ?: cached()
        val backups = listOfNotNull(previous?.takeUnless { it == permanentOrigin }, seedOrigin, permanentOrigin).distinct()
        lines = discover(backups)
        val fresh = lines.mapNotNull { publicRoot(it.origin) }.distinct()
        val origins = fresh.ifEmpty { backups }
        replacePoolLocked(origins)
        deadline = clock.elapsedNow().inWholeMilliseconds + if (fresh.isEmpty()) 60_000L else refreshAfterMs
    }

    private fun replacePoolLocked(origins: List<String>) {
        // PublicPages shares this SiteDirectory's client, so close() is a no-op on non-owned pools.
        pool = PublicPages(
            origins = origins,
            networkKey = { networkMonitor?.state?.value?.generation ?: 0L },
            httpClient = client,
        )
    }

    suspend fun status(): List<RouteTracker.Status> = mutex.withLock {
        pool?.status().orEmpty()
    }

    suspend fun onNetworkChanged() = mutex.withLock {
        pool?.networkChanged()
        lastNetworkGen = networkMonitor?.state?.value?.generation
    }

    data class Article(val url: String, val host: String, val post: PostDetail)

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

    suspend fun <T> get(path: String, parse: (String, String) -> T): T = mutex.withLock {
        require(path.startsWith("/") && !path.startsWith("//") && '?' !in path && '#' !in path)
        val currentGen = networkMonitor?.state?.value?.generation
        if (currentGen != null && currentGen != lastNetworkGen) {
            lastNetworkGen = currentGen
            pool?.networkChanged()
        }
        if (pool == null || clock.elapsedNow().inWholeMilliseconds >= deadline) {
            refreshLocked()
        }
        val validHome: (String) -> Boolean = { html ->
            "post-card" in html && PageParsers.parseCategories(html).isNotEmpty() &&
                ListParser.parse(html, permanentOrigin).items.isNotEmpty()
        }
        suspend fun read(pages: PublicPages): T {
            var resolvedOrigin: String? = null
            val result = pages.get(path, validHome) { html, url ->
                parse(html, url).also { resolvedOrigin = normalizeOrigin(url) }
            }
            resolvedOrigin?.let { remember(it) }
            return result
        }
        try {
            return@withLock read(requireNotNull(pool))
        } catch (e: PageAttemptsFailed) {
            // The one retry is already spent. Rediscover on the next request, never replay twice.
            deadline = 0L
            throw e
        } catch (_: NoHealthyOrigin) {
            // A new publication can retire every address at once. Rediscover before falling back.
            refreshLocked()
            val fallback = listOfNotNull(lastGood, seedOrigin, permanentOrigin)
            val candidates = lines.mapNotNull { publicRoot(it.origin) } + fallback
            replacePoolLocked(candidates.distinct())
            return@withLock read(requireNotNull(pool))
        }
    }

    override fun close() {
        if (ownsClient) client.close()
    }

    companion object {
        const val DEFAULT_REFRESH_MS: Long = 15 * 60_000L
        const val DEFAULT_PERMANENT: String = "https://mrds.com"
        const val DEFAULT_SEED: String = "https://ajagnafdfbmwjpvabc.qqhixzqh.cc"
        val DEFAULT_FALLBACK_PORTALS: List<String> = listOf("https://mrdsb2.com", "https://meiridasai33.com")
        private const val MAX_DIRECTORY_BYTES = 1024 * 1024
        private val HOST_REGEX = Regex("""[a-zA-Z0-9.-]+[.][a-zA-Z]{2,}""")
    }
}
