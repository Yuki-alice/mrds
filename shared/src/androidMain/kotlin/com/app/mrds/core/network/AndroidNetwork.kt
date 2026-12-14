package com.app.mrds.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import dev.jordond.connectivity.Connectivity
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
import java.io.File
import java.io.IOException
import java.net.InetAddress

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

internal class FileOriginCache(private val file: File) : OriginCache {
    override suspend fun read(): String? = withContext(Dispatchers.IO) {
        if (file.isFile && file.length() < 300) file.readText() else null
    }

    override suspend fun write(origin: String) = withContext(Dispatchers.IO) {
        val parent = file.absoluteFile.parentFile
        parent?.mkdirs()
        val temp = File.createTempFile("origin-", ".tmp", parent)
        try {
            temp.writeText(origin)
            if (!temp.renameTo(file)) {
                file.writeText(origin)
            }
        } finally {
            if (temp.exists()) temp.delete()
        }
    }
}

internal class AndroidNetworkMonitor(context: Context) : NetworkMonitor {
    private val appContext = context.applicationContext
    private val cm = appContext.getSystemService(ConnectivityManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val connectivity = Connectivity(scope = scope) { autoStart = false }
    private val _state = MutableStateFlow(readCurrentState(generation = 0L))
    override val state: StateFlow<NetworkState> = _state.asStateFlow()
    private var collectorJob: Job? = null

    override fun start() {
        if (collectorJob != null) return
        connectivity.start()
        collectorJob = scope.launch {
            applyStatus(connectivity.status())
            connectivity.statusUpdates.collect { status ->
                applyStatus(status)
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
        scope.cancel()
    }

    private fun applyStatus(status: Connectivity.Status) {
        val nextConnected = status.isConnected
        val nextKind = when (status) {
            is Connectivity.Status.Disconnected -> NetworkKind.OFFLINE
            is Connectivity.Status.Connected -> resolveKind(status.metered)
        }
        val prev = _state.value
        if (prev.connected != nextConnected || prev.kind != nextKind) {
            _state.value = NetworkState(nextConnected, nextKind, prev.generation + 1L)
        }
    }

    private fun readCurrentState(generation: Long): NetworkState {
        val network = cm?.activeNetwork ?: return NetworkState(false, NetworkKind.OFFLINE, generation)
        val caps = cm.getNetworkCapabilities(network) ?: return NetworkState(false, NetworkKind.OFFLINE, generation)
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        if (!hasInternet) return NetworkState(false, NetworkKind.OFFLINE, generation)
        val kind = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkKind.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkKind.CELLULAR
            else -> NetworkKind.OTHER
        }
        return NetworkState(true, kind, generation)
    }

    private fun resolveKind(metered: Boolean): NetworkKind {
        val network = cm?.activeNetwork
        val caps = network?.let { cm.getNetworkCapabilities(it) }
        return when {
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> NetworkKind.WIFI
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> NetworkKind.CELLULAR
            metered -> NetworkKind.CELLULAR
            else -> NetworkKind.WIFI
        }
    }
}
