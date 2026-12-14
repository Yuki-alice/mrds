package com.app.mrds.core.network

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

internal actual fun platformHostValidator(): HostValidator = HostValidator { host ->
    val lower = host.lowercase()
    if (lower == "localhost" || lower.endsWith(".local") || lower.endsWith(".internal") || lower.endsWith(".localhost")) {
        return@HostValidator false
    }
    val ipv4 = Regex("""(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})""").matchEntire(lower)
    if (ipv4 != null) {
        val (a, b, _, _) = ipv4.destructured.let { listOf(it.component1().toInt(), it.component2().toInt(), 0, 0) }
        if (a == 0 || a == 10 || a == 127 || (a == 169 && b == 254) || (a == 172 && b in 16..31) || (a == 192 && b == 168) || a >= 224) {
            return@HostValidator false
        }
    }
    true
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
