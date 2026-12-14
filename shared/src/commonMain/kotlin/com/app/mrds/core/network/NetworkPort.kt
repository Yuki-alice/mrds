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
