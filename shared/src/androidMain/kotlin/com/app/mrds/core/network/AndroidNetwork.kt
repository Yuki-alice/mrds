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
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.NetworkInterface
import kotlin.concurrent.Volatile

@Volatile
private var activeVpnTransport: Boolean = false

internal actual fun platformHostValidator(): HostValidator = HostValidator { host ->
    withContext(Dispatchers.IO) {
        try {
            val ips = InetAddress.getAllByName(host)
            ips.isNotEmpty() && ips.all {
                NetworkInterface.getByInetAddress(it) == null &&
                    (publicAddress(it.address) || isAndroidVpnFakeIp(it))
            }
        } catch (_: IOException) {
            false
        }
    }
}

private fun isAndroidVpnFakeIp(address: InetAddress): Boolean {
    if (!isFakeIpAddress(address.address)) return false
    if (activeVpnTransport) return true
    return try {
        val local = DatagramSocket().use { socket ->
            socket.connect(address, 443)
            socket.localAddress
        }
        if (local.isAnyLocalAddress || local.isLoopbackAddress) return false
        val device = NetworkInterface.getByInetAddress(local) ?: return false
        if (!device.isUp || device.isLoopback) return false
        val name = "${device.name} ${device.displayName}".lowercase()
        device.isPointToPoint || device.isVirtual || ANDROID_VPN_TOKENS.any { it in name }
    } catch (_: IOException) {
        false
    } catch (_: SecurityException) {
        false
    }
}

private val ANDROID_VPN_TOKENS = listOf("tun", "utun", "ppp", "wg", "vpn", "clash", "meta", "sing")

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
    private var activeNetwork = cm?.activeNetwork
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
        val network = cm?.activeNetwork
        val prev = _state.value
        val snapshot = readCurrentState(prev.generation)
        if (network == null && status.isConnected) return
        if (snapshot != prev || activeNetwork != network) {
            activeNetwork = network
            _state.value = snapshot.copy(generation = prev.generation + 1)
        }
    }

    private fun readCurrentState(generation: Long): NetworkState {
        val manager = cm ?: run {
            activeVpnTransport = false
            return NetworkState(false, NetworkKind.OFFLINE, generation)
        }
        val network = manager.activeNetwork ?: run {
            activeVpnTransport = false
            return NetworkState(false, NetworkKind.OFFLINE, generation)
        }
        val caps = manager.getNetworkCapabilities(network) ?: run {
            activeVpnTransport = false
            return NetworkState(false, NetworkKind.OFFLINE, generation)
        }
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        if (!hasInternet) {
            activeVpnTransport = false
            return NetworkState(false, NetworkKind.OFFLINE, generation)
        }
        activeVpnTransport = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ||
            @Suppress("DEPRECATION")
            manager.allNetworks.any { candidate ->
                manager.getNetworkCapabilities(candidate)
                    ?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
            }
        val kind = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkKind.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkKind.CELLULAR
            else -> NetworkKind.OTHER
        }
        return NetworkState(true, kind, generation)
    }
}
