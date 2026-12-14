package com.app.mrds.core.network

import dev.jordond.connectivity.Connectivity
import kotlinx.cinterop.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.Foundation.NSUserDefaults
import platform.darwin.freeifaddrs
import platform.darwin.getifaddrs
import platform.darwin.ifaddrs
import platform.posix.*

@OptIn(ExperimentalForeignApi::class)
internal actual fun platformHostValidator(): HostValidator = HostValidator { host ->
    withContext(Dispatchers.IO) {
        val allowFakeIp = hasActiveUtunInterface()
        memScoped {
            val answers = alloc<CPointerVar<addrinfo>>()
            if (getaddrinfo(host, null, null, answers.ptr) != 0) return@memScoped false
            val head = answers.value ?: return@memScoped false
            try {
                var cursor: CPointer<addrinfo>? = head
                while (cursor != null) {
                    val record = cursor.pointed
                    val addr = record.ai_addr ?: return@memScoped false
                    val bytes = when (record.ai_family) {
                        AF_INET -> addr.reinterpret<sockaddr_in>().pointed.sin_addr.ptr.readBytes(4)
                        AF_INET6 -> addr.reinterpret<sockaddr_in6>().pointed.sin6_addr.ptr.readBytes(16)
                        else -> return@memScoped false
                    }
                    if (!publicAddress(bytes) && !(allowFakeIp && isFakeIpAddress(bytes))) {
                        return@memScoped false
                    }
                    cursor = record.ai_next
                }
                true
            } finally {
                freeaddrinfo(head)
            }
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun hasActiveUtunInterface(): Boolean = memScoped {
    val headVar = alloc<CPointerVar<ifaddrs>>()
    if (getifaddrs(headVar.ptr) != 0) return false
    val head = headVar.value ?: return false
    try {
        var cursor: CPointer<ifaddrs>? = head
        while (cursor != null) {
            val ifa = cursor.pointed
            val name = ifa.ifa_name?.toKString().orEmpty()
            val flags = ifa.ifa_flags.toInt()
            val family = ifa.ifa_addr?.pointed?.sa_family?.toInt()
            if (name.startsWith("utun") &&
                (flags and IFF_UP) != 0 &&
                (flags and IFF_POINTOPOINT) != 0 &&
                (family == AF_INET || family == AF_INET6)
            ) {
                return true
            }
            cursor = ifa.ifa_next
        }
        false
    } finally {
        freeifaddrs(head)
    }
}

internal class IosOriginCache : OriginCache {
    private val defaults = NSUserDefaults.standardUserDefaults
    private val key = "mrds.publicOrigin"
    override suspend fun read(): String? = defaults.stringForKey(key)
    override suspend fun write(origin: String) {
        defaults.setObject(origin, forKey = key)
    }
}

internal class IosNetworkMonitor : NetworkMonitor {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val connectivity = Connectivity(scope = scope) { autoStart = false }
    private val _state = MutableStateFlow(NetworkState(connected = true, kind = NetworkKind.OTHER, generation = 0L))
    override val state: StateFlow<NetworkState> = _state.asStateFlow()
    private var collectorJob: Job? = null

    override fun start() {
        if (collectorJob != null) return
        connectivity.start()
        collectorJob = scope.launch {
            applyStatus(connectivity.status())
            connectivity.statusUpdates.collect { applyStatus(it) }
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
            is Connectivity.Status.Connected -> if (status.metered) NetworkKind.CELLULAR else NetworkKind.WIFI
        }
        val prev = _state.value
        if (prev.connected != nextConnected || prev.kind != nextKind) {
            _state.value = NetworkState(nextConnected, nextKind, prev.generation + 1L)
        }
    }
}
