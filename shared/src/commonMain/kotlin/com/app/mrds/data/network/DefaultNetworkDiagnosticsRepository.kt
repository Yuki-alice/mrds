package com.app.mrds.data.network

import com.app.mrds.core.domain.NetworkDiagnosticsRepository
import com.app.mrds.core.model.NetworkStatus
import com.app.mrds.core.model.NetworkTransport
import com.app.mrds.core.model.RouteHealth
import com.app.mrds.core.network.NetworkKind
import com.app.mrds.core.network.NetworkMonitor
import com.app.mrds.core.network.RouteTracker
import com.app.mrds.core.network.SiteDirectory
import io.ktor.http.Url
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal class DefaultNetworkDiagnosticsRepository(
    private val networkMonitor: NetworkMonitor,
    private val siteDirectory: SiteDirectory,
) : NetworkDiagnosticsRepository {
    override fun getNetworkStatusStream(): Flow<NetworkStatus> =
        networkMonitor.state.map { state ->
            NetworkStatus(
                connected = state.connected,
                transport = when (state.kind) {
                    NetworkKind.OFFLINE -> NetworkTransport.OFFLINE
                    NetworkKind.WIFI -> NetworkTransport.WIFI
                    NetworkKind.CELLULAR -> NetworkTransport.CELLULAR
                    NetworkKind.OTHER -> NetworkTransport.OTHER
                },
                generation = state.generation,
            )
        }

    override fun getMetricsStream() = siteDirectory.meter.metricsStream

    override suspend fun getRouteHealth(): List<RouteHealth> =
        siteDirectory.status().map { it.toDomain() }

    override suspend fun refreshRoutes(): List<RouteHealth> {
        siteDirectory.refresh()
        return siteDirectory.status().map { it.toDomain() }
    }

    private fun RouteTracker.Status.toDomain(): RouteHealth {
        val host = runCatching { Url(origin).host.lowercase() }.getOrDefault(origin)
        val masked = if (host.length > 6) {
            "${host.take(2)}***${host.takeLast(4)}"
        } else {
            host
        }
        return RouteHealth(
            hostLabel = "https://$masked",
            healthy = failures == 0 && lastSuccessMs != null,
            latencyMs = latencyMs,
            error = error,
            active = active,
        )
    }
}
