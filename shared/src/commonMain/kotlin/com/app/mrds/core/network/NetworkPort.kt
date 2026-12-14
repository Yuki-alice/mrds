package com.app.mrds.core.network

import kotlinx.coroutines.flow.StateFlow

internal enum class NetworkKind {
    OFFLINE,
    WIFI,
    CELLULAR,
    OTHER,
}

internal data class NetworkState(
    val connected: Boolean,
    val kind: NetworkKind,
    val generation: Long = 0L,
)

internal interface NetworkMonitor : AutoCloseable {
    val state: StateFlow<NetworkState>
    fun start()
    fun stop()
}

internal fun interface HostValidator {
    suspend fun isPublicHost(host: String): Boolean
}

internal interface OriginCache {
    suspend fun read(): String?
    suspend fun write(origin: String)
}

internal class InMemoryOriginCache(initial: String? = null) : OriginCache {
    private var current: String? = initial

    override suspend fun read(): String? = current

    override suspend fun write(origin: String) {
        current = origin
    }
}

internal expect fun platformHostValidator(): HostValidator

/** Accept only routable unicast DNS answers. The whole answer set must pass. */
internal fun publicAddress(bytes: ByteArray): Boolean {
    fun octet(i: Int) = bytes[i].toInt() and 255
    if (bytes.size == 16) {
        val mapped = (0..9).all { octet(it) == 0 } && octet(10) == 255 && octet(11) == 255
        val nat64 = octet(0) == 0 && octet(1) == 0x64 && octet(2) == 255 && octet(3) == 0x9b &&
            (4..11).all { octet(it) == 0 }
        if (mapped || nat64) {
            return publicAddress(bytes.copyOfRange(12, 16))
        }
        // Global unicast only, excluding documentation and transition ranges.
        return octet(0) in 0x20..0x3f &&
            !(octet(0) == 0x20 && octet(1) == 1 && octet(2) == 0x0d && octet(3) == 0xb8) &&
            !(octet(0) == 0x20 && octet(1) == 2)
    }
    if (bytes.size != 4) return false
    val a = octet(0)
    val b = octet(1)
    val c = octet(2)
    return a in 1..223 && a != 10 && a != 127 &&
        !(a == 100 && b in 64..127) && !(a == 169 && b == 254) &&
        !(a == 172 && b in 16..31) && !(a == 192 && b == 168) &&
        !(a == 192 && b == 0 && (c == 0 || c == 2)) &&
        !(a == 198 && (b in 18..19 || (b == 51 && c == 100))) &&
        !(a == 203 && b == 0 && c == 113)
}

/** Match RFC 2544 benchmarking space (198.18.0.0/15) commonly assigned by TUN/Fake-IP proxies. */
internal fun isFakeIpAddress(bytes: ByteArray): Boolean {
    fun octet(i: Int) = bytes[i].toInt() and 255
    if (bytes.size == 16) {
        val mapped = (0..9).all { octet(it) == 0 } && octet(10) == 255 && octet(11) == 255
        val nat64 = octet(0) == 0 && octet(1) == 0x64 && octet(2) == 255 && octet(3) == 0x9b &&
            (4..11).all { octet(it) == 0 }
        return (mapped || nat64) && isFakeIpAddress(bytes.copyOfRange(12, 16))
    }
    if (bytes.size != 4) return false
    val a = octet(0)
    val b = octet(1)
    val c = octet(2)
    val d = octet(3)
    if (a != 198 || b !in 18..19) return false
    return !(b == 18 && c == 0 && d <= 1)
}
