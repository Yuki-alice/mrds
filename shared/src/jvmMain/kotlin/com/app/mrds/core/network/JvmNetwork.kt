package com.app.mrds.core.network

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.DatagramSocket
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
            ips.isNotEmpty() && ips.all { address ->
                NetworkInterface.getByInetAddress(address) == null &&
                    (publicAddress(address.address) || isTunnelMapping(address))
            }
        } catch (_: IOException) {
            false
        }
    }
}

/**
 * Fake-IP proxies on desktop map domains into 198.18.0.0/15 via an active TUN/virtual adapter.
 * Confirm the OS routes the target through a live non-loopback virtual/TUN interface (0 packets sent).
 */
private fun isTunnelMapping(address: InetAddress): Boolean {
    if (!isFakeIpAddress(address.address)) return false
    return try {
        val local = DatagramSocket().use { socket ->
            socket.connect(address, 443)
            socket.localAddress
        }
        if (local.isAnyLocalAddress || local.isLoopbackAddress) return false
        val device = NetworkInterface.getByInetAddress(local) ?: return false
        if (!device.isUp || device.isLoopback) return false
        val localBytes = local.address
        val inCommonTunSubnet = localBytes.size == 4 && (
            isFakeIpAddress(localBytes) ||
                ((localBytes[0].toInt() and 255) == 198 && (localBytes[1].toInt() and 255) == 18) ||
                ((localBytes[0].toInt() and 255) == 172 && (localBytes[1].toInt() and 255) == 19)
            )
        val label = "${device.name} ${device.displayName}".lowercase()
        val hasTunLabel = TUNNEL_INTERFACE_TOKENS.any { it in label }
        device.isPointToPoint || device.isVirtual || inCommonTunSubnet || hasTunLabel
    } catch (_: IOException) {
        false
    } catch (_: SecurityException) {
        false
    }
}

private val TUNNEL_INTERFACE_TOKENS = listOf(
    "tun", "utun", "tap", "wintun", "tunnel", "meta", "clash",
    "mihomo", "sing", "wireguard", "wg", "vpn", "proxy", "v2ray", "nekoray",
)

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

/** Interface changes are local hints. Reachability is measured by actual page requests. */
internal class JvmNetworkMonitor : NetworkMonitor {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(NetworkState(true, NetworkKind.OTHER))
    override val state: StateFlow<NetworkState> = _state.asStateFlow()
    private var collectorJob: Job? = null
    private var signature: Int? = null

    override fun start() {
        if (collectorJob != null) return
        collectorJob = scope.launch {
            while (isActive) {
                val next = try {
                    jvmNetworkSignature()
                } catch (_: IOException) {
                    null
                }
                if (next != null && signature != next) {
                    val connected = next != 0
                    val previous = _state.value
                    if (signature != null || previous.connected != connected) {
                        val kind = if (connected) NetworkKind.OTHER else NetworkKind.OFFLINE
                        _state.value = NetworkState(connected, kind, previous.generation + 1)
                    }
                    signature = next
                }
                delay(5_000)
            }
        }
    }

    override fun stop() {
        collectorJob?.cancel()
        collectorJob = null
    }

    override fun close() {
        stop()
        scope.cancel()
    }
}
