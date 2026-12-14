package com.app.mrds.core.network

import io.ktor.client.HttpClient
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.request.prepareGet
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.TimeSource

internal class NoHealthyOrigin : Exception("No healthy origin")
internal class PageAttemptsFailed(cause: Throwable) : Exception("Page attempts failed", cause)
internal class NonRetryableHttpException(val statusCode: Int) : Exception("HTTP $statusCode")

internal fun normalizeOrigin(value: String): String {
    val url = Url(value)
    require(url.host.isNotBlank() && url.user == null && url.password == null && url.fragment.isEmpty())
    val isHttps = url.protocol == URLProtocol.HTTPS && (url.specifiedPort == 0 || url.specifiedPort == 443)
    val isLoopback = url.protocol == URLProtocol.HTTP && url.host == "127.0.0.1" && url.port > 0
    require(isHttps || isLoopback) { "Unsupported origin: $value" }
    return if (isLoopback) "http://127.0.0.1:${url.port}" else "https://${url.host.lowercase()}"
}

/** Anonymous GET only. No cookies, credentials, automatic redirects or mirror discovery from arbitrary links. */
internal class PublicPages(
    origins: List<String>,
    timeoutMs: Long = 8_000L,
    private val networkKey: () -> Long = { 0L },
    httpClient: HttpClient? = null,
) : AutoCloseable {
    private val ownsClient = httpClient == null
    private val client = httpClient ?: createPublicHttpClient(timeoutMs = timeoutMs)
    private val clock = TimeSource.Monotonic.markNow()
    private fun now() = clock.elapsedNow().inWholeMilliseconds
    private val tracker = RouteTracker(origins.map(::normalizeOrigin))
    private val mutex = Mutex()
    private var nextProbe = 0L
    private var previousNetwork: Long? = null

    suspend fun networkChanged() = mutex.withLock {
        resetRouteState()
    }

    private fun resetRouteState() {
        tracker.networkChanged()
        nextProbe = 0L
    }

    suspend fun status(): List<RouteTracker.Status> = mutex.withLock {
        tracker.snapshot()
    }

    /** Recheck origins on first use, after a network change and periodically during use. */
    suspend fun <T> get(path: String, checkProbe: (String) -> Boolean, parse: (String, String) -> T): T = mutex.withLock {
        require(path.startsWith("/") && !path.startsWith("//"))
        val network = networkKey()
        if (previousNetwork != network) {
            resetRouteState()
            previousNetwork = network
        }
        if (now() >= nextProbe) {
            val targets = tracker.snapshot().filter { it.retryAtMs <= now() }
            val results = coroutineScope {
                targets.map { state ->
                    async {
                        val before = now()
                        val page = try {
                            read(state.origin + "/")
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            null
                        }
                        Triple(state.origin, now() - before, page)
                    }
                }.awaitAll()
            }
            for ((origin, elapsed, page) in results) {
                tracker.record(origin, now(), elapsed, page != null && checkProbe(page))
            }
            if (tracker.snapshot().none { it.failures == 0 && it.lastSuccessMs != null }) {
                nextProbe = 0L
                throw NoHealthyOrigin()
            }
            nextProbe = now() + 60_000L
        }

        var previous: String? = null
        var failure: Throwable? = null
        repeat(2) {
            val origin = tracker.select(now(), previous)
                ?: throw failure?.let { PageAttemptsFailed(it) } ?: NoHealthyOrigin()
            val fullUrl = origin + path
            require(normalizeOrigin(fullUrl) == origin)
            val before = now()
            try {
                val page = read(fullUrl)
                val result = parse(page, fullUrl)
                tracker.record(origin, now(), now() - before, true)
                return@withLock result
            } catch (e: CancellationException) {
                throw e
            } catch (e: NonRetryableHttpException) {
                throw e
            } catch (e: Exception) {
                tracker.record(origin, now(), now() - before, false)
                failure = e
                previous = origin
            }
        }
        throw PageAttemptsFailed(requireNotNull(failure))
    }

    private suspend fun read(url: String): String {
        try {
            return client.prepareGet(url).execute { response ->
                response.readLimitedUtf8(MAX_PAGE_BYTES)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ClientRequestException) {
            throw NonRetryableHttpException(e.response.status.value)
        }
    }

    override fun close() {
        if (ownsClient) client.close()
    }

    private companion object {
        const val MAX_PAGE_BYTES = 8 * 1024 * 1024
    }
}
