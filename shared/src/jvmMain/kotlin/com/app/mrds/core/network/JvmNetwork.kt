package com.app.mrds.core.network

import dev.jordond.connectivity.Connectivity
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

internal fun URI.origin(): String {
    require(host != null && rawUserInfo == null && rawFragment == null)
    require(scheme == "https" || (scheme == "http" && host == "127.0.0.1"))
    return "$scheme://$rawAuthority"
}

internal actual fun platformHostValidator(): HostValidator = HostValidator { host ->
    withContext(Dispatchers.IO) {
        try {
            val ips = InetAddress.getAllByName(host)
            ips.none {
                it.isAnyLocalAddress || it.isLoopbackAddress || it.isLinkLocalAddress ||
                    it.isSiteLocalAddress || it.isMulticastAddress ||
                    (it.address.size == 16 && (it.address.first().toInt() and 254) == 252)
            }
        } catch (_: IOException) {
            false
        }
    }
}

internal class FileOriginCache(private val path: Path) : OriginCache {
    override suspend fun read(): String? = withContext(Dispatchers.IO) {
        if (Files.isRegularFile(path) && Files.size(path) < 300) Files.readString(path) else null
    }

    override suspend fun write(origin: String) {
        withContext(Dispatchers.IO) {
            val parent = Files.createDirectories(path.toAbsolutePath().parent)
            val file = Files.createTempFile(parent, "origin-", ".tmp")
            try {
                Files.writeString(file, origin)
                Files.move(file, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } finally {
                Files.deleteIfExists(file)
            }
        }
    }
}

internal fun jvmNetworkSignature(): Int =
    NetworkInterface.getNetworkInterfaces().asSequence()
        .filter { it.isUp && !it.isLoopback }
        .flatMap { it.inetAddresses.asSequence() }
        .toSet()
        .hashCode()

internal class JvmNetworkMonitor(
    httpClient: HttpClient? = null,
) : NetworkMonitor {
    private val ownsClient = httpClient == null
    private val client = httpClient ?: createPublicHttpClient(timeoutMs = 5_000L)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val connectivity = Connectivity(scope = scope, httpClient = client) { autoStart = false }
    private val _state = MutableStateFlow(NetworkState(connected = true, kind = NetworkKind.OTHER, generation = 0L))
    override val state: StateFlow<NetworkState> = _state.asStateFlow()
    private var collectorJob: Job? = null

    override fun start() {
        if (collectorJob != null) return
        connectivity.start()
        collectorJob = scope.launch {
            connectivity.statusUpdates.collect { status ->
                val nextConnected = status.isConnected
                val nextKind = if (nextConnected) NetworkKind.OTHER else NetworkKind.OFFLINE
                val prev = _state.value
                if (prev.connected != nextConnected || prev.kind != nextKind) {
                    _state.value = NetworkState(nextConnected, nextKind, prev.generation + 1L)
                }
            }
        }
    }

    override fun stop() {
        collectorJob?.cancel()
        collectorJob = null
        connectivity.stop()
    }

    override fun close() {
        stop()
        connectivity.close()
        if (ownsClient) client.close()
        scope.cancel()
    }
}
