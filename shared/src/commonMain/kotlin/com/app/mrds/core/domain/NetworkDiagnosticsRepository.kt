package com.app.mrds.core.domain

import com.app.mrds.core.model.NetworkMetrics
import com.app.mrds.core.model.NetworkStatus
import com.app.mrds.core.model.RouteHealth
import kotlinx.coroutines.flow.Flow

interface NetworkDiagnosticsRepository {
    fun getNetworkStatusStream(): Flow<NetworkStatus>

    fun getMetricsStream(): Flow<NetworkMetrics>

    suspend fun getRouteHealth(): List<RouteHealth>

    suspend fun refreshRoutes(): List<RouteHealth>
}
