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
import kotlinx.coroutines.withContext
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
        check("only-if-cached" !in request.headers["Cache-Control"].orEmpty()) { "Image unavailable offline" }
        return network.executeRequest(request) { response ->
            check(response.code == 200) { "Image HTTP ${response.code}" }
            val length = response.headers["Content-Length"]?.toLongOrNull()
            require(length == null || length in 1..MAX_BYTES)
            val buffer = Buffer()
            val limited = object : Sink by buffer {
                override fun write(source: Buffer, byteCount: Long) {
                    require(byteCount <= MAX_BYTES - buffer.size) { "Image exceeds transfer limit" }
                    buffer.write(source, byteCount)
                }
            }
            limited.buffer().use { checkNotNull(response.body).writeTo(it) }
            require(length == null || length == buffer.size)
            val bytes = withContext(Dispatchers.Default) {
                ArticleImageFormat.unpack(buffer.readByteArray())
            }
            // The original transport headers (including encrypted length) don't describe the image.
            block(response.copy(headers = NetworkHeaders.EMPTY, body = NetworkResponseBody(Buffer().write(bytes))))
        }
    }

    private companion object {
        const val MAX_BYTES = 32L * 1024 * 1024
    }
}

/** App-scoped loader. Only tests supply a dedicated cache directory and loopback origin. */
internal class ArticleImageLoader(
    private val context: PlatformContext,
    origins: Set<String> = setOf("https://pic.tukqxb.cn"),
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
                    removeFailedImage(key)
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
