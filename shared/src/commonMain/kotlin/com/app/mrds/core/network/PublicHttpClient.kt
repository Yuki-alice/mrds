package com.app.mrds.core.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.utils.io.cancel
import io.ktor.utils.io.readAvailable
import okio.Buffer

internal class PageTooLargeException(limitBytes: Int) : Exception("Response exceeded $limitBytes bytes")

/** Koin owns the engine. The image client borrows it with separate response and timeout policies. */
internal class PublicTransport : AutoCloseable {
    val client = createPublicHttpClient()
    override fun close() = client.close()
}

private val AnonymousRequests = createClientPlugin("AnonymousRequests") {
    onRequest { request, _ ->
        request.headers.remove(HttpHeaders.Authorization)
        request.headers.remove(HttpHeaders.ProxyAuthorization)
        request.headers.remove(HttpHeaders.Cookie)
    }
}

internal fun createPublicHttpClient(
    engine: HttpClientEngine? = null,
    timeoutMs: Long = 10_000L,
    image: Boolean = false,
): HttpClient {
    fun io.ktor.client.HttpClientConfig<*>.configure() {
        followRedirects = false
        expectSuccess = !image
        install(AnonymousRequests)
        install(HttpTimeout) {
            connectTimeoutMillis = minOf(timeoutMs, 5_000L)
            socketTimeoutMillis = minOf(timeoutMs, if (image) 15_000L else 7_000L)
            requestTimeoutMillis = timeoutMs
        }
    }
    return if (engine != null) {
        HttpClient(engine) { configure() }
    } else {
        HttpClient { configure() }
    }
}

internal suspend fun HttpResponse.readLimitedUtf8(maxBytes: Int): String {
    val declared = headers[HttpHeaders.ContentLength]?.toLongOrNull()
    if (declared != null && declared > maxBytes) {
        throw PageTooLargeException(maxBytes)
    }
    val channel = bodyAsChannel()
    val buffer = Buffer()
    val chunk = ByteArray(16_384)
    while (true) {
        val read = channel.readAvailable(chunk, 0, chunk.size)
        if (read < 0) break
        if (read == 0) continue
        if (buffer.size + read > maxBytes) {
            channel.cancel()
            throw PageTooLargeException(maxBytes)
        }
        buffer.write(chunk, 0, read)
    }
    return buffer.readUtf8()
}
