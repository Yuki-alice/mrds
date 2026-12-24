package com.app.mrds.core.media

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.annotation.ExperimentalCoilApi
import coil3.disk.DiskCache
import coil3.fetch.Fetcher
import coil3.intercept.Interceptor
import coil3.key.Keyer
import coil3.network.DeDupeConcurrentRequestStrategy
import coil3.network.NetworkClient
import coil3.network.NetworkFetcher
import coil3.network.NetworkHeaders
import coil3.network.NetworkRequest
import coil3.network.NetworkResponse
import coil3.network.NetworkResponseBody
import coil3.network.ktor3.asNetworkClient
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.Options
import coil3.request.SuccessResult
import coil3.serviceLoaderEnabled
import coil3.size.Precision
import coil3.size.Scale
import coil3.toUri
import com.app.mrds.core.network.createPublicHttpClient
import com.github.panpf.zoomimage.coil.CoilHttpImageSource
import com.github.panpf.zoomimage.subsampling.SubsamplingImage
import com.github.panpf.zoomimage.subsampling.toByteArray
import io.ktor.client.HttpClient
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import okio.Buffer
import okio.ByteString.Companion.encodeUtf8
import okio.Path
import okio.Sink
import okio.buffer
import okio.use

/** Include the entire URL until the site provides a reliable resource version. Never log its query. */
internal data class ArticleImageModel(val address: String) {
    val key = "mrds-image-v1-" + address.encodeUtf8().sha256().hex()
    override fun toString(): String = key
}

/** Marker for fetch/transport/payload failures; Interceptor must never evict good disk originals for these. */
internal interface ImageFetchFailure

internal class ImageHttpException(val code: Int) :
    IllegalStateException("Image HTTP $code"), ImageFetchFailure {
    val retryable: Boolean get() = code >= 500 || code == 429
}

/** CDN empty/HTML body, size mismatch or bad ciphertext; callers still see IllegalArgumentException. */
internal class ImagePayloadException(message: String, cause: Throwable? = null) :
    IllegalArgumentException(message, cause), ImageFetchFailure {
    val retryable: Boolean get() = true
}

internal class ImageTransportException(message: String, cause: Throwable? = null) :
    Exception(message, cause), ImageFetchFailure

private val Throwable.retryableFetch: Boolean
    get() = when (this) {
        is ImageHttpException -> retryable
        is ImagePayloadException -> retryable
        is ImageTransportException -> true
        else -> false
    }

/** Validate and unpack a network miss before Coil writes its disk entry. */
private class ArticleImageFetcherFactory(
    private val network: NetworkClient,
    private val origins: Set<String>,
) : Fetcher.Factory<ArticleImageModel>, NetworkClient {
    @OptIn(ExperimentalCoilApi::class)
    private val delegate = NetworkFetcher.Factory(
        networkClient = { this },
        concurrentRequestStrategy = { DeDupeConcurrentRequestStrategy() },
    )

    override fun create(data: ArticleImageModel, options: Options, imageLoader: ImageLoader) = Fetcher {
        require(options.diskCacheKey == data.key)
        val url = Url(data.address)
        require(url.user == null && url.password == null && url.fragment.isEmpty())
        val secure = url.protocol == URLProtocol.HTTPS && url.port == 443
        val local = url.protocol == URLProtocol.HTTP && url.host == "127.0.0.1"
        require(secure || local) { "Insecure image address" }
        val origin = if (local) "http://127.0.0.1:${url.port}" else "https://${url.host}"
        require(origin in origins) { "Unapproved image origin" }
        checkNotNull(delegate.create(url.toString().toUri(), options, imageLoader)).fetch()
    }

    override suspend fun <T> executeRequest(
        request: NetworkRequest,
        block: suspend (NetworkResponse) -> T,
    ): T {
        if ("only-if-cached" in request.headers["Cache-Control"].orEmpty()) {
            throw ImageHttpException(408)
        }
        var lastError: Throwable? = null
        for (attempt in 0 until MAX_FETCH_ATTEMPTS) {
            try {
                val (meta, unpacked) = fetchUnpacked(request)
                // Only invoke Coil's callback once we hold verified unpacked image bytes, outside retry scope.
                return block(
                    meta.copy(
                        headers = NetworkHeaders.EMPTY,
                        body = NetworkResponseBody(Buffer().write(unpacked)),
                    ),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                lastError = e
                if (!e.retryableFetch || attempt == MAX_FETCH_ATTEMPTS - 1) break
            }
            delay(RETRY_BACKOFF_MS.getOrElse(attempt) { RETRY_BACKOFF_MS.last() })
        }
        throw lastError ?: ImageTransportException("Image fetch failed")
    }

    private suspend fun fetchUnpacked(request: NetworkRequest): Pair<NetworkResponse, ByteArray> =
        try {
            network.executeRequest(request) { response ->
                if (response.code != 200) throw ImageHttpException(response.code)
                val length = response.headers["Content-Length"]?.toLongOrNull()
                if (length != null && (length < 0 || length > MAX_BYTES)) {
                    throw ImagePayloadException("Invalid image Content-Length: $length")
                }
                val buffer = Buffer()
                val limited = object : Sink by buffer {
                    override fun write(source: Buffer, byteCount: Long) {
                        if (byteCount > MAX_BYTES - buffer.size) throw ImagePayloadException("Image exceeds transfer limit")
                        buffer.write(source, byteCount)
                    }
                }
                limited.buffer().use { response.body?.writeTo(it) ?: throw ImagePayloadException("Missing image body") }
                val raw = buffer.readByteArray()
                if (raw.isEmpty()) throw ImagePayloadException("Empty image payload from CDN")
                val encoding = response.headers["Content-Encoding"]
                if (length != null && (encoding.isNullOrBlank() || encoding.equals("identity", true)) && length != raw.size.toLong()) {
                    throw ImagePayloadException("Image length mismatch: expected $length, got ${raw.size}")
                }
                val unpacked = try {
                    withContext(Dispatchers.Default) { ArticleImageFormat.unpack(raw) }
                } catch (e: IllegalArgumentException) {
                    throw ImagePayloadException("Unrecognized image payload: ${e.message}", e)
                }
                response to unpacked
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is ImageFetchFailure) throw e
            throw ImageTransportException("Image transport failed: ${e.message}", e)
        }

    private companion object {
        const val MAX_BYTES = 32L * 1024 * 1024
        const val MAX_FETCH_ATTEMPTS = 3
        val RETRY_BACKOFF_MS = longArrayOf(200L, 600L)
    }
}

/** App-scoped loader. Only tests supply a dedicated cache directory and loopback origin. */
internal class ArticleImageLoader(
    private val context: PlatformContext,
    origins: Set<String> = ArticleMediaOrigins.images,
    cacheDirectory: Path? = null,
    sharedClient: HttpClient? = null,
) : AutoCloseable {
    private val client = createPublicHttpClient(sharedClient?.engine, timeoutMs = 30_000L, image = true)
    private val ownedCache = cacheDirectory?.let { DiskCache.Builder().directory(it).build() }
    val coil: ImageLoader = ImageLoader.Builder(context)
        .serviceLoaderEnabled(false)
        .decoderCoroutineContext(Dispatchers.Default.limitedParallelism(3))
        .apply { if (ownedCache != null) diskCache(ownedCache) }
        .components {
            add(Keyer<ArticleImageModel> { data, _ -> data.key })
            add(ArticleImageFetcherFactory(client.asNetworkClient(), origins))
            // A plausible header can still hide a corrupt pixel stream. Don't pin a decode failure.
            add(Interceptor { chain ->
                val result = chain.proceed()
                val key = chain.request.diskCacheKey
                if (result is ErrorResult && key != null && chain.request.diskCachePolicy.writeEnabled) {
                    // Fetch/transport failures (e.g. transient CDN empty responses) must not wipe a good local original.
                    if (result.throwable !is ImageFetchFailure) removeFailedImage(key)
                }
                result
            })
        }
        .build()

    private suspend fun removeFailedImage(key: String) {
        withContext(Dispatchers.IO) { coil.diskCache?.remove(key) }
    }

    fun request(address: String, previewSize: Int = 1280): ImageRequest {
        require(previewSize in 1..2048)
        val model = ArticleImageModel(address)
        return ImageRequest.Builder(context)
            .data(model)
            .diskCacheKey(model.key)
            .size(previewSize)
            .scale(Scale.FIT)
            .precision(Precision.INEXACT)
            .build()
    }

    suspend fun load(address: String, previewSize: Int = 1280): SuccessResult {
        return when (val result = coil.execute(request(address, previewSize))) {
            is SuccessResult -> result
            is ErrorResult -> throw result.throwable
        }
    }

    /** Offline export is explicit. Ordinary previews don't read a second copy of the original. */
    suspend fun original(result: SuccessResult): ByteArray = withContext(Dispatchers.IO) {
        subsamplingSource(result).imageSource.create().toByteArray()
    }

    fun subsamplingSource(result: SuccessResult): SubsamplingImage {
        require(result.request.data is ArticleImageModel)
        return SubsamplingImage(CoilHttpImageSource.Factory(context, coil, result.request))
    }

    override fun close() {
        coil.shutdown()
        ownedCache?.shutdown()
        client.close()
    }
}
