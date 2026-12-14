package com.app.mrds.core.domain

import com.app.mrds.core.model.NetworkStatus
import com.app.mrds.core.model.RouteHealth
import kotlinx.coroutines.flow.Flow

interface NetworkDiagnosticsRepository {
    fun getNetworkStatusStream(): Flow<NetworkStatus>

    suspend fun getRouteHealth(): List<RouteHealth>

    suspend fun refreshRoutes(): List<RouteHealth>
}
