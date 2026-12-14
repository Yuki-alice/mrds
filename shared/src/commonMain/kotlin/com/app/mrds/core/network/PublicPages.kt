package com.app.mrds.core.network

import com.app.mrds.core.error.toAppError
import io.ktor.client.HttpClient
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.timeout
import io.ktor.client.request.prepareGet
import io.ktor.http.Url
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.TimeSource

internal class NoHealthyOrigin : Exception("No healthy origin")
internal class PageAttemptsFailed(cause: Throwable, val attempted: Set<String> = emptySet()) :
    Exception("Page attempts failed", cause)
internal class NonRetryableHttpException(val statusCode: Int) : Exception("HTTP $statusCode")

private val rootPattern = Regex(
    """https://((?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]{2,63})(?::443)?/?""",
    RegexOption.IGNORE_CASE,
)

internal fun httpsRoot(value: String): String? {
    if (value.length > 270) return null
    val host = rootPattern.matchEntire(value.trim())?.groupValues?.get(1)?.lowercase() ?: return null
    if (host.length > 253 || host.substringAfterLast('.') in setOf("localhost", "local", "internal", "lan")) return null
    return "https://$host"
}

/** A probe validates both DNS and the site contract before sending any page paths. */
internal class PublicPages(
    origins: List<String>,
    private val timeoutMs: Long = 10_000L,
    private val networkKey: () -> Long = { 0L },
    httpClient: HttpClient? = null,
    private val hostValidator: HostValidator = platformHostValidator(),
    private val meter: NetworkMeter = NetworkMeter(),
    private val allowTestLoopback: Boolean = false,
    owner: CoroutineScope? = null,
    private val probeSlots: Semaphore = Semaphore(3),
) : AutoCloseable {
    private val ownsClient = httpClient == null
    private val client = httpClient ?: createPublicHttpClient(timeoutMs = timeoutMs)
    private val ownsScope = owner == null
    private val scope = owner ?: CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val clock = TimeSource.Monotonic.markNow()
    private fun now() = clock.elapsedNow().inWholeMilliseconds
    private val tracker = RouteTracker(origins.map {
        httpsRoot(it) ?: run {
            require(allowTestLoopback && it.matches(Regex("""http://127\.0\.0\.1:[0-9]+""")))
            it
        }
    })
    private val mutex = Mutex()
    private val probeLock = Mutex()
    private var previousNetwork = networkKey()
    private var epoch = 0L
    private var nextProbe = 0L

    internal class Home(val origin: String, val html: String)

    suspend fun networkChanged() = mutex.withLock { reset() }

    private fun reset() {
        previousNetwork = networkKey()
        epoch++
        tracker.networkChanged()
        nextProbe = 0L
    }

    suspend fun status(): List<RouteTracker.Status> = mutex.withLock { tracker.snapshot() }

    private fun ready(excluded: Set<String>): Boolean {
        if (previousNetwork != networkKey()) reset()
        return now() < nextProbe && tracker.select(now(), excluded.firstOrNull(), verifiedOnly = true) != null
    }

    /** Only concurrent cold misses wait on this gate. Status and warm reads never take it. */
    suspend fun probe(
        checkProbe: (String) -> Boolean,
        all: Boolean = false,
        excluded: Set<String> = emptySet(),
    ): Home? = probeLock.withLock {
        val (version, targets) = mutex.withLock {
            if (ready(excluded) && !all) return null
            epoch to tracker.snapshot().filter { it.origin !in excluded && (all || it.retryAtMs <= now()) }
        }
        val tasks = targets.mapIndexed { index, state ->
            suspend {
                if (!all) delay((index / 2) * 350L)
                val origin = state.origin
                val start = now()
                try {
                    val html = probeSlots.withPermit {
                        check((allowTestLoopback && origin.startsWith("http://")) ||
                            hostValidator.isPublicHost(Url(origin).host))
                        read("$origin/", probe = true).also { check(checkProbe(it)) }
                    }
                    record(version, origin, start, null)
                    Home(origin, html)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    record(version, origin, start, e)
                    null
                }
            }
        }
        val winner = if (all) {
            val results = coroutineScope { tasks.map { async { it() } }.awaitAll() }
            val best = mutex.withLock { tracker.select(now(), verifiedOnly = true) }
            results.filterNotNull().firstOrNull { it.origin == best }
        } else {
            withTimeoutOrNull(8_000L) { scope.firstSuccess(tasks) }
        } ?: throw NoHealthyOrigin()
        mutex.withLock {
            if (version != epoch || previousNetwork != networkKey()) throw NoHealthyOrigin()
            nextProbe = now() + 60_000L
            tracker.select(now(), verifiedOnly = true)
        }
        winner
    }

    private suspend fun record(version: Long, origin: String, start: Long, error: Exception?) {
        currentCoroutineContext().ensureActive()
        val reason = when (error) {
            null -> null
            is ResponseException -> "HTTP " + error.response.status.value
            else -> error.toAppError().type.name
        }
        mutex.withLock {
            if (version == epoch && previousNetwork == networkKey()) {
                tracker.record(origin, now(), now() - start, error == null, reason)
            }
        }
    }

    suspend fun <T> get(
        path: String,
        checkProbe: (String) -> Boolean,
        initialHome: Home? = null,
        attempts: Int = 2,
        parse: (String, String) -> T,
    ): T {
        require(path.startsWith("/") && !path.startsWith("//") && path.none { it in "?#\\" || it.isISOControl() })
        val tried = mutableSetOf<String>()
        var failure: Exception? = null
        repeat(attempts) { attempt ->
            val home = if (mutex.withLock { ready(tried) }) initialHome?.takeIf { tried.isEmpty() } else try {
                probe(checkProbe, excluded = tried)
            } catch (e: NoHealthyOrigin) {
                throw failure?.let { PageAttemptsFailed(it, tried) } ?: e
            }
            val (version, origin) = mutex.withLock {
                epoch to (home?.origin ?: tracker.select(now(), tried.firstOrNull(), verifiedOnly = true) ?: throw NoHealthyOrigin())
            }
            tried += origin
            val url = origin + path
            val start = now()
            try {
                val reused = home?.takeIf { path == "/" }
                if (attempt > 0) meter.retry()
                val html = reused?.html ?: read(url, firstAttempt = attempt == 0 && attempts > 1)
                if (path == "/" && reused == null) check(checkProbe(html))
                val result = parse(html, url)
                if (reused == null) {
                    record(version, origin, start, null)
                    meter.page(now() - start)
                }
                return result
            } catch (e: CancellationException) {
                throw e
            } catch (e: NonRetryableHttpException) {
                meter.failure("HTTP " + e.statusCode)
                throw e
            } catch (e: Exception) {
                record(version, origin, start, e)
                meter.failure(if (e is ResponseException) "HTTP " + e.response.status.value else e.toAppError().type.name)
                failure = e
            }
        }
        throw PageAttemptsFailed(requireNotNull(failure), tried)
    }

    private suspend fun read(url: String, probe: Boolean = false, firstAttempt: Boolean = false): String {
        meter.request()
        try {
            return client.prepareGet(url) {
                if (probe || firstAttempt) timeout {
                    requestTimeoutMillis = minOf(if (probe) 5_500L else 6_000L, timeoutMs)
                }
            }.execute { response -> response.readLimitedUtf8(8 * 1024 * 1024) }
        } catch (e: ClientRequestException) {
            throw NonRetryableHttpException(e.response.status.value)
        }
    }

    override fun close() {
        if (ownsScope) scope.cancel()
        if (ownsClient) client.close()
    }
}
